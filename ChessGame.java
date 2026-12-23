import javax.swing.*;
import java.awt.*;
import java.awt.event.*;
import java.awt.font.GlyphVector;
import java.util.*;
import java.util.List;

public class ChessGame extends JPanel {

    record Move(int from, int to, char promo) {}

    /** 棋盤狀態:大寫為白棋,小寫為黑棋,'.' 為空格。索引 0 是 a8。 */
    static class Pos {
        char[] b = ("rnbqkbnr" + "pppppppp" + "........".repeat(4)
                + "PPPPPPPP" + "RNBQKBNR").toCharArray();
        boolean white = true;
        int castle = 15;   // 1:白短 2:白長 4:黑短 8:黑長
        int ep = -1;       // 可吃過路兵的目標格
        int half = 0;      // 五十步規則計數
        Move last;

        Pos copy() {
            Pos p = new Pos();
            p.b = b.clone();
            p.white = white;
            p.castle = castle;
            p.ep = ep;
            p.half = half;
            return p;
        }

        String key() { return new String(b) + white + castle + ep; }
    }

    static final int[][] KNIGHT = {{1,2},{2,1},{-1,2},{-2,1},{1,-2},{2,-1},{-1,-2},{-2,-1}};
    static final int[][] ORTHO = {{1,0},{-1,0},{0,1},{0,-1}};
    static final int[][] DIAG = {{1,1},{1,-1},{-1,1},{-1,-1}};
    static final int[][] ALL = {{1,0},{-1,0},{0,1},{0,-1},{1,1},{1,-1},{-1,1},{-1,-1}};

    // ---------- 規則 ----------

    static boolean onBoard(int r, int c) { return r >= 0 && r < 8 && c >= 0 && c < 8; }

    static boolean isColor(char x, boolean white) {
        return x != '.' && Character.isUpperCase(x) == white;
    }

    static char at(Pos p, int r, int c) {
        return onBoard(r, c) ? p.b[r * 8 + c] : ' ';
    }

    static boolean is(char x, char type, boolean white) {
        return x == (white ? Character.toUpperCase(type) : type);
    }

    static boolean attacked(Pos p, int sq, boolean byWhite) {
        int r = sq / 8, c = sq % 8;
        int pr = byWhite ? r + 1 : r - 1;
        if (is(at(p, pr, c - 1), 'p', byWhite) || is(at(p, pr, c + 1), 'p', byWhite)) return true;
        for (int[] d : KNIGHT)
            if (is(at(p, r + d[0], c + d[1]), 'n', byWhite)) return true;
        for (int[] d : ALL) {
            if (is(at(p, r + d[0], c + d[1]), 'k', byWhite)) return true;
            char slider = (d[0] == 0 || d[1] == 0) ? 'r' : 'b';
            int y = r + d[0], x = c + d[1];
            while (onBoard(y, x) && p.b[y * 8 + x] == '.') { y += d[0]; x += d[1]; }
            char t = at(p, y, x);
            if (is(t, slider, byWhite) || is(t, 'q', byWhite)) return true;
        }
        return false;
    }

    static boolean inCheck(Pos p, boolean white) {
        char king = white ? 'K' : 'k';
        for (int i = 0; i < 64; i++)
            if (p.b[i] == king) return attacked(p, i, !white);
        return false;
    }

    static List<Move> legalMoves(Pos p) {
        List<Move> out = new ArrayList<>();
        for (int i = 0; i < 64; i++) {
            if (!isColor(p.b[i], p.white)) continue;
            int r = i / 8, c = i % 8;
            switch (Character.toLowerCase(p.b[i])) {
                case 'p' -> pawn(p, i, out);
                case 'n' -> step(p, i, KNIGHT, false, out);
                case 'b' -> step(p, i, DIAG, true, out);
                case 'r' -> step(p, i, ORTHO, true, out);
                case 'q' -> step(p, i, ALL, true, out);
                case 'k' -> {
                    step(p, i, ALL, false, out);
                    int home = p.white ? 60 : 4;
                    int bit = p.white ? 1 : 4;
                    boolean enemy = !p.white;
                    if (r * 8 + c == home && !attacked(p, home, enemy)) {
                        if ((p.castle & bit) != 0 && p.b[home + 1] == '.' && p.b[home + 2] == '.'
                                && !attacked(p, home + 1, enemy))
                            out.add(new Move(i, home + 2, ' '));
                        if ((p.castle & (bit * 2)) != 0 && p.b[home - 1] == '.' && p.b[home - 2] == '.'
                                && p.b[home - 3] == '.' && !attacked(p, home - 1, enemy))
                            out.add(new Move(i, home - 2, ' '));
                    }
                }
            }
        }
        out.removeIf(m -> inCheck(apply(p, m), p.white));
        return out;
    }

    static void step(Pos p, int i, int[][] dirs, boolean slide, List<Move> out) {
        for (int[] d : dirs) {
            int y = i / 8 + d[0], x = i % 8 + d[1];
            while (onBoard(y, x) && !isColor(p.b[y * 8 + x], p.white)) {
                out.add(new Move(i, y * 8 + x, ' '));
                if (!slide || p.b[y * 8 + x] != '.') break;
                y += d[0];
                x += d[1];
            }
        }
    }

    static void pawn(Pos p, int i, List<Move> out) {
        int r = i / 8, c = i % 8, dir = p.white ? -1 : 1, start = p.white ? 6 : 1;
        if (at(p, r + dir, c) == '.') {
            addPawn(i, (r + dir) * 8 + c, out);
            if (r == start && at(p, r + 2 * dir, c) == '.')
                out.add(new Move(i, (r + 2 * dir) * 8 + c, ' '));
        }
        for (int dc : new int[]{-1, 1}) {
            if (!onBoard(r + dir, c + dc)) continue;
            int to = (r + dir) * 8 + c + dc;
            if (isColor(p.b[to], !p.white) || to == p.ep) addPawn(i, to, out);
        }
    }

    static void addPawn(int from, int to, List<Move> out) {
        if (to < 8 || to >= 56)
            for (char x : "qrbn".toCharArray()) out.add(new Move(from, to, x));
        else
            out.add(new Move(from, to, ' '));
    }

    static Pos apply(Pos p, Move m) {
        Pos n = p.copy();
        char piece = n.b[m.from()];
        char type = Character.toLowerCase(piece);
        boolean capture = n.b[m.to()] != '.';
        n.b[m.to()] = piece;
        n.b[m.from()] = '.';
        n.ep = -1;
        if (type == 'p') {
            if (m.to() == p.ep) n.b[m.to() + (p.white ? 8 : -8)] = '.';
            if (Math.abs(m.to() - m.from()) == 16) {
                int c = m.to() % 8;
                char foe = p.white ? 'p' : 'P';
                if ((c > 0 && n.b[m.to() - 1] == foe) || (c < 7 && n.b[m.to() + 1] == foe))
                    n.ep = (m.from() + m.to()) / 2;
            }
            if (m.promo() != ' ')
                n.b[m.to()] = p.white ? Character.toUpperCase(m.promo()) : m.promo();
        }
        if (type == 'k' && Math.abs(m.to() - m.from()) == 2) {   // 王車易位
            boolean shortSide = m.to() > m.from();
            int rookFrom = shortSide ? m.from() + 3 : m.from() - 4;
            int rookTo = shortSide ? m.from() + 1 : m.from() - 1;
            n.b[rookTo] = n.b[rookFrom];
            n.b[rookFrom] = '.';
        }
        for (int sq : new int[]{m.from(), m.to()}) {
            switch (sq) {
                case 60 -> n.castle &= ~3;
                case 63 -> n.castle &= ~1;
                case 56 -> n.castle &= ~2;
                case 4 -> n.castle &= ~12;
                case 7 -> n.castle &= ~4;
                case 0 -> n.castle &= ~8;
                default -> {}
            }
        }
        n.half = (capture || type == 'p') ? 0 : p.half + 1;
        n.white = !p.white;
        n.last = m;
        return n;
    }

    // ---------- 電腦 (Alpha-Beta) ----------

    static int evaluate(Pos p) {
        int score = 0;
        for (int i = 0; i < 64; i++) {
            char x = p.b[i];
            if (x == '.') continue;
            int v = switch (Character.toLowerCase(x)) {
                case 'p' -> 100;
                case 'n' -> 320;
                case 'b' -> 330;
                case 'r' -> 500;
                case 'q' -> 900;
                default -> 0;
            };
            if ("pnbPNB".indexOf(x) >= 0)   // 鼓勵佔中央
                v += 14 - (Math.abs(2 * (i / 8) - 7) + Math.abs(2 * (i % 8) - 7));
            score += Character.isUpperCase(x) ? v : -v;
        }
        return p.white ? score : -score;
    }

    static int search(Pos p, int depth, int alpha, int beta) {
        if (depth == 0) return evaluate(p);
        List<Move> moves = legalMoves(p);
        if (moves.isEmpty()) return inCheck(p, p.white) ? -100000 - depth : 0;
        moves.sort(Comparator.comparing((Move m) -> p.b[m.to()] == '.'));
        for (Move m : moves) {
            int s = -search(apply(p, m), depth - 1, -beta, -alpha);
            if (s >= beta) return beta;
            alpha = Math.max(alpha, s);
        }
        return alpha;
    }

    static Move bestMove(Pos p) {
        List<Move> moves = legalMoves(p);
        Collections.shuffle(moves);
        Move best = null;
        int alpha = -1_000_000;
        for (Move m : moves) {
            int s = -search(apply(p, m), 2, -1_000_000, -alpha);
            if (s > alpha) { alpha = s; best = m; }
        }
        return best;
    }

    // ---------- 介面 ----------

    static final int CELL = 80;
    final Deque<Pos> history = new ArrayDeque<>();
    final JLabel status = new JLabel();
    final JCheckBox vsAI = new JCheckBox("對電腦(你執白)", true);
    Pos pos = new Pos();
    int selected = -1;
    int generation = 0;   // 用來丟棄過期的電腦計算結果
    boolean over = false;

    ChessGame() {
        setPreferredSize(new Dimension(CELL * 8, CELL * 8));
        addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                click(e.getX() / CELL, e.getY() / CELL);
            }
        });
        vsAI.addActionListener(e -> refresh());
        refresh();
    }

    void click(int c, int r) {
        if (over || !onBoard(r, c) || (vsAI.isSelected() && !pos.white)) return;
        int sq = r * 8 + c;
        if (selected >= 0) {
            List<Move> found = legalMoves(pos).stream()
                    .filter(m -> m.from() == selected && m.to() == sq).toList();
            if (!found.isEmpty()) {
                Move move = found.get(0);
                if (found.size() > 1) {   // 升變
                    String[] names = {"后", "車", "象", "馬"};
                    int k = JOptionPane.showOptionDialog(this, "選擇升變棋子", "升變",
                            JOptionPane.DEFAULT_OPTION, JOptionPane.QUESTION_MESSAGE,
                            null, names, names[0]);
                    move = found.get(Math.max(k, 0));
                }
                play(move);
                return;
            }
        }
        selected = isColor(pos.b[sq], pos.white) ? sq : -1;
        repaint();
    }

    void play(Move m) {
        history.push(pos);
        pos = apply(pos, m);
        refresh();
    }

    void refresh() {
        int gen = ++generation;
        selected = -1;
        over = true;
        String side = pos.white ? "白方" : "黑方";
        long same = history.stream().filter(h -> h.key().equals(pos.key())).count();
        String rest = new String(pos.b).replaceAll("[.kK]", "");

        if (legalMoves(pos).isEmpty())
            status.setText(inCheck(pos, pos.white)
                    ? "將死!" + (pos.white ? "黑方" : "白方") + "獲勝" : "逼和,平手");
        else if (pos.half >= 100) status.setText("五十步規則,平手");
        else if (same >= 2) status.setText("三次重複局面,平手");
        else if (rest.isEmpty() || rest.matches("[nNbB]")) status.setText("子力不足,平手");
        else {
            over = false;
            status.setText(side + "走棋" + (inCheck(pos, pos.white) ? "(將軍!)" : ""));
        }
        repaint();

        if (!over && vsAI.isSelected() && !pos.white) {
            status.setText("電腦思考中…");
            Pos snapshot = pos;
            new SwingWorker<Move, Void>() {
                @Override
                protected Move doInBackground() { return bestMove(snapshot); }

                @Override
                protected void done() {
                    if (gen != generation) return;
                    try { play(get()); }
                    catch (Exception ex) { status.setText("電腦發生錯誤:" + ex.getMessage()); }
                }
            }.execute();
        }
    }

    void newGame() {
        history.clear();
        pos = new Pos();
        refresh();
    }

    void undo() {
        if (history.isEmpty()) return;
        pos = history.pop();
        if (vsAI.isSelected() && !pos.white && !history.isEmpty()) pos = history.pop();
        refresh();
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        super.paintComponent(graphics);
        Graphics2D g = (Graphics2D) graphics;
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        Font font = new Font("Segoe UI Symbol", Font.PLAIN, 62);
        List<Move> moves = selected >= 0 ? legalMoves(pos) : List.of();

        for (int i = 0; i < 64; i++) {
            int x = i % 8 * CELL, y = i / 8 * CELL;
            boolean light = (i / 8 + i % 8) % 2 == 0;
            g.setColor(light ? new Color(240, 217, 181) : new Color(181, 136, 99));
            g.fillRect(x, y, CELL, CELL);
            if (i == selected || (pos.last != null && (i == pos.last.from() || i == pos.last.to()))) {
                g.setColor(new Color(255, 235, 60, 110));
                g.fillRect(x, y, CELL, CELL);
            }
            char piece = pos.b[i];
            if (piece != '.') {
                if (Character.toLowerCase(piece) == 'k' && inCheck(pos, Character.isUpperCase(piece))) {
                    g.setColor(new Color(220, 40, 40, 150));
                    g.fillOval(x + 4, y + 4, CELL - 8, CELL - 8);
                }
                String glyph = String.valueOf("\u265A\u265B\u265C\u265D\u265E\u265F"
                        .charAt("kqrbnp".indexOf(Character.toLowerCase(piece))));
                GlyphVector gv = font.createGlyphVector(g.getFontRenderContext(), glyph);
                Rectangle box = gv.getVisualBounds().getBounds();
                Shape shape = gv.getOutline(x + (CELL - box.width) / 2f - box.x,
                        y + (CELL - box.height) / 2f - box.y);
                boolean w = Character.isUpperCase(piece);
                g.setColor(w ? Color.WHITE : new Color(30, 30, 30));
                g.fill(shape);
                g.setColor(w ? Color.BLACK : new Color(200, 200, 200));
                g.setStroke(new BasicStroke(1.2f));
                g.draw(shape);
            }
            for (Move m : moves) {
                if (m.from() == selected && m.to() == i) {
                    g.setColor(new Color(30, 130, 60, 160));
                    g.fillOval(x + CELL / 2 - 10, y + CELL / 2 - 10, 20, 20);
                    break;
                }
            }
        }
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            ChessGame game = new ChessGame();
            JButton restart = new JButton("新遊戲");
            restart.addActionListener(e -> game.newGame());
            JButton undo = new JButton("悔棋");
            undo.addActionListener(e -> game.undo());

            JPanel bar = new JPanel(new FlowLayout(FlowLayout.LEFT, 12, 6));
            bar.add(restart);
            bar.add(undo);
            bar.add(game.vsAI);
            bar.add(game.status);

            JFrame frame = new JFrame("西洋棋");
            frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
            frame.add(bar, BorderLayout.NORTH);
            frame.add(game, BorderLayout.CENTER);
            frame.pack();
            frame.setResizable(false);
            frame.setLocationRelativeTo(null);
            frame.setVisible(true);
        });
    }
}
