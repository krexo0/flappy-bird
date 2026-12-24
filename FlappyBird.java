import java.awt.*;
import java.awt.event.*;
import java.awt.geom.AffineTransform;
import java.io.*;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.Random;
import javax.swing.*;

public class FlappyBird extends JPanel implements ActionListener, KeyListener, MouseListener {
    private static final int WIDTH = 440;
    private static final int HEIGHT = 660;
    private static final int GROUND_H = 110;
    private static final int PLAY_H = HEIGHT - GROUND_H;

    private static final int PIPE_W = 72;
    private static final int PIPE_CAP_H = 26;
    private static final int PIPE_GAP = 162;
    private static final int PIPE_SPEED = 3;

    private static final double GRAVITY = 0.48;
    private static final double FLAP_VELOCITY = -8.6;
    private static final int BIRD_X = 115;
    private static final int BIRD_R = 17;

    private static final File HIGHSCORE_FILE = new File("highscore.txt");

    private enum State { MENU, PLAYING, GAME_OVER }

    private static final class PipePair {
        int x;
        int gapY; // center of gap
        boolean scored;

        PipePair(int x, int gapY) {
            this.x = x;
            this.gapY = gapY;
        }
    }

    private static final class Particle {
        double x, y, vx, vy, life, maxLife, size;
        Color color;

        Particle(double x, double y, double vx, double vy, double size, double life, Color color) {
            this.x = x;
            this.y = y;
            this.vx = vx;
            this.vy = vy;
            this.size = size;
            this.life = life;
            this.maxLife = life;
            this.color = color;
        }
    }

    private static final class Cloud {
        double x, y, scale, speed;

        Cloud(double x, double y, double scale, double speed) {
            this.x = x;
            this.y = y;
            this.scale = scale;
            this.speed = speed;
        }
    }

    private final Timer timer = new Timer(16, this);
    private final Random rng = new Random();

    private State state = State.MENU;
    private double birdY = PLAY_H * 0.46;
    private double velocityY = 0;
    private double birdAngle = 0;
    private double wingPhase = 0;
    private double menuBob = 0;

    private int score = 0;
    private int bestScore = loadBestScore();
    private boolean isNewBest = false;

    private double groundOffset = 0;
    private double hillOffset = 0;
    private double flashAlpha = 0;
    private double shakeTime = 0;
    private int frameCount = 0;

    private final ArrayList<PipePair> pipes = new ArrayList<>();
    private final ArrayList<Particle> particles = new ArrayList<>();
    private final ArrayList<Cloud> clouds = new ArrayList<>();

    public FlappyBird() {
        setPreferredSize(new Dimension(WIDTH, HEIGHT));
        setFocusable(true);
        addKeyListener(this);
        addMouseListener(this);
        initClouds();
        timer.start();
    }

    private void initClouds() {
        clouds.clear();
        clouds.add(new Cloud(40, 95, 1.0, 0.35));
        clouds.add(new Cloud(210, 145, 0.75, 0.22));
        clouds.add(new Cloud(350, 75, 1.2, 0.45));
    }

    private void startGame() {
        state = State.PLAYING;
        birdY = PLAY_H * 0.46;
        velocityY = FLAP_VELOCITY;
        birdAngle = -0.35;
        score = 0;
        isNewBest = false;
        flashAlpha = 0;
        shakeTime = 0;
        pipes.clear();
        particles.clear();
        spawnPipe(WIDTH + 120);
        spawnFlapParticles(BIRD_X - 10, birdY + 6, 7);
    }

    private void flap() {
        if (state == State.MENU) {
            startGame();
            return;
        }
        if (state == State.PLAYING) {
            velocityY = FLAP_VELOCITY;
            wingPhase = 0;
            spawnFlapParticles(BIRD_X - 10, birdY + 6, 6);
        } else if (state == State.GAME_OVER) {
            startGame();
        }
    }

    private void spawnPipe(int x) {
        int minCenter = PIPE_GAP / 2 + 65;
        int maxCenter = PLAY_H - PIPE_GAP / 2 - 65;
        int gapY = minCenter + rng.nextInt(Math.max(1, maxCenter - minCenter));
        pipes.add(new PipePair(x, gapY));
    }

    private void spawnFlapParticles(double x, double y, int count) {
        for (int i = 0; i < count; i++) {
            double vx = -1.5 - rng.nextDouble() * 2.2;
            double vy = -1.0 + rng.nextDouble() * 2.5;
            double size = 4 + rng.nextDouble() * 5;
            particles.add(new Particle(x, y, vx, vy, size, 18 + rng.nextInt(10), new Color(255, 255, 255, 220)));
        }
    }

    private void spawnHitParticles(double x, double y) {
        for (int i = 0; i < 18; i++) {
            double angle = rng.nextDouble() * Math.PI * 2;
            double speed = 1.5 + rng.nextDouble() * 5.0;
            Color c = (i % 2 == 0) ? new Color(255, 214, 51) : new Color(255, 138, 36);
            particles.add(new Particle(x, y, Math.cos(angle) * speed, Math.sin(angle) * speed,
                    5 + rng.nextDouble() * 5, 24 + rng.nextInt(12), c));
        }
    }

    private void triggerGameOver() {
        if (state == State.GAME_OVER) return;
        state = State.GAME_OVER;
        flashAlpha = 0.85;
        shakeTime = 14;
        spawnHitParticles(BIRD_X, birdY);
        if (score > bestScore) {
            bestScore = score;
            isNewBest = true;
            saveBestScore(bestScore);
        }
    }

    private int loadBestScore() {
        if (!HIGHSCORE_FILE.exists()) return 0;
        try (BufferedReader br = new BufferedReader(new FileReader(HIGHSCORE_FILE))) {
            return Math.max(0, Integer.parseInt(br.readLine().trim()));
        } catch (Exception ignored) {
            return 0;
        }
    }

    private void saveBestScore(int value) {
        try (BufferedWriter bw = new BufferedWriter(new FileWriter(HIGHSCORE_FILE))) {
            bw.write(Integer.toString(value));
        } catch (IOException ignored) {
        }
    }

    @Override
    public void actionPerformed(ActionEvent e) {
        frameCount++;

        // Clouds always drift gently
        for (Cloud c : clouds) {
            c.x -= c.speed;
            if (c.x < -120 * c.scale) {
                c.x = WIDTH + 60;
                c.y = 55 + rng.nextInt(135);
            }
        }

        // Particles update
        Iterator<Particle> pit = particles.iterator();
        while (pit.hasNext()) {
            Particle p = pit.next();
            p.x += p.vx;
            p.y += p.vy;
            p.vy += 0.14;
            p.life--;
            if (p.life <= 0) pit.remove();
        }

        if (flashAlpha > 0) flashAlpha = Math.max(0, flashAlpha - 0.06);
        if (shakeTime > 0) shakeTime--;

        if (state == State.MENU) {
            menuBob += 0.08;
            birdY = PLAY_H * 0.45 + Math.sin(menuBob) * 10;
            birdAngle = Math.sin(menuBob) * 0.08;
            wingPhase += 0.22;
            groundOffset = (groundOffset + PIPE_SPEED * 0.7) % 36;
            hillOffset = (hillOffset + 0.4) % 220;
            repaint();
            return;
        }

        if (state == State.PLAYING) {
            velocityY += GRAVITY;
            birdY += velocityY;

            // Smooth tilt based on velocity
            double targetAngle = velocityY < 0 ? -0.42 : Math.min(Math.PI / 2.2, (velocityY - 2) * 0.085);
            birdAngle += (targetAngle - birdAngle) * 0.18;
            wingPhase += (velocityY < 0) ? 0.45 : 0.16;

            groundOffset = (groundOffset + PIPE_SPEED) % 36;
            hillOffset = (hillOffset + 0.65) % 220;

            // Ceiling clamp
            if (birdY - BIRD_R < 0) {
                birdY = BIRD_R;
                velocityY = 0;
            }

            // Ground collision
            if (birdY + BIRD_R >= PLAY_H) {
                birdY = PLAY_H - BIRD_R;
                triggerGameOver();
            }

            // Pipes movement & collision
            for (PipePair p : pipes) {
                p.x -= PIPE_SPEED;

                int topBottom = p.gapY - PIPE_GAP / 2;
                int bottomTop = p.gapY + PIPE_GAP / 2;

                Rectangle topPipe = new Rectangle(p.x, 0, PIPE_W, topBottom);
                Rectangle bottomPipe = new Rectangle(p.x, bottomTop, PIPE_W, PLAY_H - bottomTop);

                // Forgiving circular hitbox inset slightly
                int hitR = BIRD_R - 3;
                if (circleIntersectsRect(BIRD_X, birdY, hitR, topPipe) ||
                    circleIntersectsRect(BIRD_X, birdY, hitR, bottomPipe)) {
                    triggerGameOver();
                    break;
                }

                if (!p.scored && p.x + PIPE_W / 2 < BIRD_X) {
                    p.scored = true;
                    score++;
                }
            }

            pipes.removeIf(p -> p.x + PIPE_W < -20);
            if (pipes.isEmpty() || pipes.get(pipes.size() - 1).x < WIDTH - 235) {
                spawnPipe(WIDTH + 20);
            }
        } else if (state == State.GAME_OVER) {
            // Let the bird fall to the ground after hitting a pipe
            if (birdY + BIRD_R < PLAY_H) {
                velocityY += GRAVITY * 1.15;
                birdY = Math.min(PLAY_H - BIRD_R, birdY + velocityY);
                birdAngle = Math.min(Math.PI / 2, birdAngle + 0.09);
            }
        }

        repaint();
    }

    private boolean circleIntersectsRect(double cx, double cy, double r, Rectangle rect) {
        double closestX = Math.max(rect.x, Math.min(cx, rect.x + rect.width));
        double closestY = Math.max(rect.y, Math.min(cy, rect.y + rect.height));
        double dx = cx - closestX;
        double dy = cy - closestY;
        return (dx * dx + dy * dy) < (r * r);
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

        // Screen shake on impact
        if (shakeTime > 0) {
            double mag = shakeTime * 0.55;
            g2.translate((rng.nextDouble() * 2 - 1) * mag, (rng.nextDouble() * 2 - 1) * mag);
        }

        drawSkyAndScenery(g2);
        drawPipes(g2);
        drawGround(g2);
        drawParticles(g2);
        drawBird(g2);
        drawHUD(g2);

        // Hit flash
        if (flashAlpha > 0) {
            g2.setColor(new Color(255, 255, 255, (int) (flashAlpha * 255)));
            g2.fillRect(0, 0, WIDTH, HEIGHT);
        }

        g2.dispose();
    }

    private void drawSkyAndScenery(Graphics2D g2) {
        GradientPaint sky = new GradientPaint(
                0, 0, new Color(68, 178, 224),
                0, PLAY_H, new Color(196, 240, 247)
        );
        g2.setPaint(sky);
        g2.fillRect(0, 0, WIDTH, PLAY_H);

        // Soft sun glow
        g2.setColor(new Color(255, 246, 196, 120));
        g2.fillOval(WIDTH - 140, 35, 95, 95);

        // Clouds
        for (Cloud c : clouds) {
            drawCloud(g2, c);
        }

        // Distant rolling hills
        g2.setColor(new Color(138, 206, 148));
        for (int start = -((int) hillOffset); start < WIDTH + 220; start += 220) {
            g2.fillOval(start, PLAY_H - 72, 160, 110);
            g2.fillOval(start + 95, PLAY_H - 56, 155, 95);
        }

        // Bushes along horizon
        g2.setColor(new Color(102, 184, 112));
        for (int x = -((int) (groundOffset * 1.4)); x < WIDTH + 80; x += 64) {
            g2.fillOval(x, PLAY_H - 26, 48, 36);
            g2.fillOval(x + 24, PLAY_H - 22, 46, 32);
        }
    }

    private void drawCloud(Graphics2D g2, Cloud c) {
        AffineTransform old = g2.getTransform();
        g2.translate(c.x, c.y);
        g2.scale(c.scale, c.scale);
        g2.setColor(new Color(255, 255, 255, 215));
        g2.fillOval(0, 14, 52, 28);
        g2.fillOval(22, 0, 56, 40);
        g2.fillOval(56, 12, 48, 30);
        g2.setTransform(old);
    }

    private void drawPipes(Graphics2D g2) {
        for (PipePair p : pipes) {
            int topH = p.gapY - PIPE_GAP / 2;
            int botY = p.gapY + PIPE_GAP / 2;
            int botH = PLAY_H - botY;

            drawSinglePipe(g2, p.x, 0, PIPE_W, topH, true);
            drawSinglePipe(g2, p.x, botY, PIPE_W, botH, false);
        }
    }

    private void drawSinglePipe(Graphics2D g2, int x, int y, int w, int h, boolean isTop) {
        if (h <= 0) return;

        GradientPaint bodyGrad = new GradientPaint(
                x, 0, new Color(62, 148, 34),
                x + w, 0, new Color(156, 232, 86)
        );
        g2.setPaint(bodyGrad);
        g2.fillRect(x, y, w, h);

        // Specular highlight strip
        g2.setColor(new Color(224, 255, 178, 120));
        g2.fillRect(x + 10, y, 10, h);

        // Outline
        g2.setColor(new Color(38, 66, 24));
        g2.setStroke(new BasicStroke(2.5f));
        g2.drawRect(x, y, w, h);

        // Cap
        int capX = x - 5;
        int capW = w + 10;
        int capY = isTop ? (y + h - PIPE_CAP_H) : y;

        GradientPaint capGrad = new GradientPaint(
                capX, 0, new Color(56, 138, 30),
                capX + capW, 0, new Color(166, 240, 96)
        );
        g2.setPaint(capGrad);
        g2.fillRoundRect(capX, capY, capW, PIPE_CAP_H, 6, 6);
        g2.setColor(new Color(38, 66, 24));
        g2.drawRoundRect(capX, capY, capW, PIPE_CAP_H, 6, 6);
    }

    private void drawGround(Graphics2D g2) {
        // Top grass lip
        g2.setColor(new Color(115, 191, 46));
        g2.fillRect(0, PLAY_H, WIDTH, 20);

        // Moving diagonal stripes on grass
        g2.setColor(new Color(154, 226, 72));
        for (int x = -36 - (int) groundOffset; x < WIDTH + 72; x += 36) {
            Polygon stripe = new Polygon(
                    new int[]{x, x + 18, x + 6, x - 12},
                    new int[]{PLAY_H, PLAY_H, PLAY_H + 20, PLAY_H + 20},
                    4
            );
            g2.fillPolygon(stripe);
        }

        // Dirt body
        GradientPaint dirt = new GradientPaint(
                0, PLAY_H + 20, new Color(222, 216, 149),
                0, HEIGHT, new Color(196, 184, 118)
        );
        g2.setPaint(dirt);
        g2.fillRect(0, PLAY_H + 20, WIDTH, GROUND_H - 20);

        g2.setColor(new Color(74, 66, 42));
        g2.setStroke(new BasicStroke(3f));
        g2.drawLine(0, PLAY_H, WIDTH, PLAY_H);
        g2.drawLine(0, PLAY_H + 20, WIDTH, PLAY_H + 20);
    }

    private void drawParticles(Graphics2D g2) {
        for (Particle p : particles) {
            float alpha = (float) Math.max(0, Math.min(1, p.life / p.maxLife));
            Color base = p.color;
            g2.setColor(new Color(base.getRed(), base.getGreen(), base.getBlue(), (int) (alpha * base.getAlpha())));
            g2.fillOval((int) (p.x - p.size / 2), (int) (p.y - p.size / 2), (int) p.size, (int) p.size);
        }
    }

    private void drawBird(Graphics2D g2) {
        AffineTransform old = g2.getTransform();
        g2.translate(BIRD_X, birdY);
        g2.rotate(birdAngle);

        // Body
        GradientPaint body = new GradientPaint(
                0, -BIRD_R, new Color(255, 232, 92),
                0, BIRD_R, new Color(242, 152, 24)
        );
        g2.setPaint(body);
        g2.fillOval(-BIRD_R, -BIRD_R, BIRD_R * 2, BIRD_R * 2);

        g2.setColor(new Color(62, 42, 18));
        g2.setStroke(new BasicStroke(2.5f));
        g2.drawOval(-BIRD_R, -BIRD_R, BIRD_R * 2, BIRD_R * 2);

        // Eye
        g2.setColor(Color.WHITE);
        g2.fillOval(2, -11, 12, 12);
        g2.setColor(new Color(32, 32, 32));
        g2.fillOval(7, -8, 6, 6);
        g2.setColor(Color.WHITE);
        g2.fillOval(9, -9, 2, 2);

        // Beak
        Polygon beak = new Polygon(
                new int[]{11, 25, 11},
                new int[]{-1, 4, 10},
                3
        );
        g2.setColor(new Color(246, 110, 36));
        g2.fillPolygon(beak);
        g2.setColor(new Color(62, 42, 18));
        g2.drawPolygon(beak);

        // Animated wing
        int wingOffset = (int) (Math.sin(wingPhase) * 5);
        g2.setColor(new Color(255, 248, 210));
        g2.fillOval(-14, -3 + wingOffset, 16, 11);
        g2.setColor(new Color(62, 42, 18));
        g2.drawOval(-14, -3 + wingOffset, 16, 11);

        g2.setTransform(old);
    }

    private void drawHUD(Graphics2D g2) {
        if (state == State.PLAYING) {
            drawOutlinedText(g2, Integer.toString(score), WIDTH / 2, 78, new Font("SansSerif", Font.BOLD, 54), true);
        } else if (state == State.MENU) {
            drawOutlinedText(g2, "FLAPPY BIRD", WIDTH / 2, 120, new Font("SansSerif", Font.BOLD, 44), true);

            // Subtle pill hint
            String hint = "SPACE / CLICK TO FLAP";
            g2.setFont(new Font("SansSerif", Font.BOLD, 16));
            FontMetrics fm = g2.getFontMetrics();
            int w = fm.stringWidth(hint) + 32;
            int x = (WIDTH - w) / 2;
            int y = PLAY_H - 95;
            g2.setColor(new Color(25, 38, 48, 175));
            g2.fillRoundRect(x, y, w, 38, 19, 19);
            g2.setColor(Color.WHITE);
            g2.drawString(hint, x + 16, y + 25);
        } else if (state == State.GAME_OVER) {
            drawOutlinedText(g2, "GAME OVER", WIDTH / 2, 130, new Font("SansSerif", Font.BOLD, 42), true);

            // Scoreboard card
            int cardW = 310, cardH = 175;
            int cardX = (WIDTH - cardW) / 2;
            int cardY = 175;

            g2.setColor(new Color(222, 214, 164));
            g2.fillRoundRect(cardX, cardY, cardW, cardH, 18, 18);
            g2.setColor(new Color(84, 68, 38));
            g2.setStroke(new BasicStroke(3f));
            g2.drawRoundRect(cardX, cardY, cardW, cardH, 18, 18);

            // Medal
            drawMedal(g2, cardX + 54, cardY + 88);

            // Score & Best
            g2.setFont(new Font("SansSerif", Font.BOLD, 14));
            g2.setColor(new Color(120, 96, 56));
            g2.drawString("SCORE", cardX + 145, cardY + 46);
            g2.drawString("BEST", cardX + 145, cardY + 106);

            g2.setFont(new Font("SansSerif", Font.BOLD, 30));
            g2.setColor(new Color(45, 36, 22));
            g2.drawString(Integer.toString(score), cardX + 145, cardY + 78);
            g2.drawString(Integer.toString(bestScore), cardX + 145, cardY + 138);

            if (isNewBest) {
                g2.setColor(new Color(214, 48, 48));
                g2.setFont(new Font("SansSerif", Font.BOLD, 12));
                g2.fillRoundRect(cardX + 225, cardY + 92, 54, 22, 10, 10);
                g2.setColor(Color.WHITE);
                g2.drawString("NEW", cardX + 237, cardY + 107);
            }

            // Restart button
            int btnW = 190, btnH = 48;
            int btnX = (WIDTH - btnW) / 2;
            int btnY = cardY + cardH + 28;
            g2.setColor(new Color(232, 118, 44));
            g2.fillRoundRect(btnX, btnY, btnW, btnH, 14, 14);
            g2.setColor(new Color(74, 38, 18));
            g2.drawRoundRect(btnX, btnY, btnW, btnH, 14, 14);
            drawOutlinedText(g2, "PLAY AGAIN", WIDTH / 2, btnY + 32, new Font("SansSerif", Font.BOLD, 20), true);
        }

        // Subtle FPS/frame pulse indicator or footer
        if (frameCount < 0) {
            g2.setColor(Color.BLACK);
        }
    }

    private void drawMedal(Graphics2D g2, int cx, int cy) {
        int r = 34;
        Color ring;
        String label;
        if (score >= 40) {
            ring = new Color(180, 235, 255);
            label = "PLAT";
        } else if (score >= 25) {
            ring = new Color(255, 215, 64);
            label = "GOLD";
        } else if (score >= 12) {
            ring = new Color(206, 216, 224);
            label = "SILV";
        } else if (score >= 5) {
            ring = new Color(205, 127, 50);
            label = "BRNZ";
        } else {
            g2.setColor(new Color(195, 186, 138));
            g2.fillOval(cx - r, cy - r, r * 2, r * 2);
            return;
        }

        g2.setColor(ring);
        g2.fillOval(cx - r, cy - r, r * 2, r * 2);
        g2.setColor(new Color(84, 68, 38));
        g2.setStroke(new BasicStroke(2.5f));
        g2.drawOval(cx - r, cy - r, r * 2, r * 2);

        g2.setFont(new Font("SansSerif", Font.BOLD, 12));
        FontMetrics fm = g2.getFontMetrics();
        g2.drawString(label, cx - fm.stringWidth(label) / 2, cy + 4);
    }

    private void drawOutlinedText(Graphics2D g2, String text, int centerX, int y, Font font, boolean centered) {
        g2.setFont(font);
        FontMetrics fm = g2.getFontMetrics();
        int x = centered ? centerX - fm.stringWidth(text) / 2 : centerX;

        g2.setColor(new Color(38, 34, 24));
        for (int dx = -3; dx <= 3; dx++) {
            for (int dy = -3; dy <= 3; dy++) {
                if (dx != 0 || dy != 0) {
                    g2.drawString(text, x + dx, y + dy);
                }
            }
        }
        g2.setColor(Color.WHITE);
        g2.drawString(text, x, y);
    }

    @Override
    public void keyPressed(KeyEvent e) {
        int code = e.getKeyCode();
        if (code == KeyEvent.VK_SPACE || code == KeyEvent.VK_UP || code == KeyEvent.VK_W) {
            flap();
        } else if (code == KeyEvent.VK_R && state == State.GAME_OVER) {
            startGame();
        }
    }

    @Override public void keyReleased(KeyEvent e) {}
    @Override public void keyTyped(KeyEvent e) {}

    @Override
    public void mousePressed(MouseEvent e) {
        flap();
    }

    @Override public void mouseClicked(MouseEvent e) {}
    @Override public void mouseReleased(MouseEvent e) {}
    @Override public void mouseEntered(MouseEvent e) {}
    @Override public void mouseExited(MouseEvent e) {}

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            JFrame frame = new JFrame("Flappy Bird — Polish Edition");
            frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
            frame.setResizable(false);
            frame.add(new FlappyBird());
            frame.pack();
            frame.setLocationRelativeTo(null);
            frame.setVisible(true);
        });
    }
}