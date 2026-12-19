package tj.umedjon.checkers;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Полноценный движок игры «Русские шашки» (8x8).
 * Поддерживает:
 * - обязательное взятие;
 * - взятие назад простой шашкой;
 * - дальнобойную дамку;
 * - превращение в дамку в процессе серии взятий с продолжением боя как дамка;
 * - правило «турецкого удара» (снятие битых шашек после серии, запрет повторного перепрыгивания);
 * - историю ходов, отмену хода и определение ничьей / победы.
 */
public class CheckersEngine {
    public static final int EMPTY = 0;
    public static final int WHITE_MAN = 1;
    public static final int WHITE_KING = 2;
    public static final int BLACK_MAN = -1;
    public static final int BLACK_KING = -2;

    public static final int WHITE = 1;
    public static final int BLACK = -1;

    public static final int STATE_PLAYING = 0;
    public static final int STATE_WHITE_WINS = 1;
    public static final int STATE_BLACK_WINS = 2;
    public static final int STATE_DRAW = 3;

    private static final int[][] DIRS = {{-1, -1}, {-1, 1}, {1, -1}, {1, 1}};

    public static class Pos {
        public final int row;
        public final int col;

        public Pos(int row, int col) {
            this.row = row;
            this.col = col;
        }

        public String toAlgebraic() {
            char file = (char) ('a' + col);
            int rank = 8 - row;
            return "" + file + rank;
        }

        public String toSpokenCoord() {
            char file = (char) ('A' + col);
            int rank = 8 - row;
            return "" + file + rank;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof Pos)) return false;
            Pos pos = (Pos) o;
            return row == pos.row && col == pos.col;
        }

        @Override
        public int hashCode() {
            return row * 31 + col;
        }
    }

    public static class Move {
        public final int startRow;
        public final int startCol;
        public final List<Pos> steps;     // Промежуточные и конечная клетки посадки
        public final List<Pos> captured;  // Сбитые шашки в порядке взятия
        public final boolean promoted;    // Произошло ли превращение в дамку
        public final int endPiece;        // Итоговый тип фигуры на конечной клетке

        public Move(int startRow, int startCol, List<Pos> steps, List<Pos> captured, boolean promoted, int endPiece) {
            this.startRow = startRow;
            this.startCol = startCol;
            this.steps = new ArrayList<>(steps);
            this.captured = new ArrayList<>(captured);
            this.promoted = promoted;
            this.endPiece = endPiece;
        }

        public boolean isCapture() {
            return !captured.isEmpty();
        }

        public int getEndRow() {
            return steps.get(steps.size() - 1).row;
        }

        public int getEndCol() {
            return steps.get(steps.size() - 1).col;
        }

        public String toNotation() {
            StringBuilder sb = new StringBuilder();
            sb.append(new Pos(startRow, startCol).toAlgebraic());
            String sep = isCapture() ? ":" : "-";
            for (Pos step : steps) {
                sb.append(sep).append(step.toAlgebraic());
            }
            if (promoted) {
                sb.append("★");
            }
            return sb.toString();
        }
    }

    public static class Snapshot {
        public final int[][] board;
        public final int currentTurn;
        public final int quietKingHalfMoves;
        public final int gameState;
        public final Move lastMove;

        public Snapshot(int[][] board, int currentTurn, int quietKingHalfMoves, int gameState, Move lastMove) {
            this.board = copyBoard(board);
            this.currentTurn = currentTurn;
            this.quietKingHalfMoves = quietKingHalfMoves;
            this.gameState = gameState;
            this.lastMove = lastMove;
        }
    }

    private int[][] board = new int[8][8];
    private int currentTurn = WHITE;
    private int quietKingHalfMoves = 0;
    private int gameState = STATE_PLAYING;
    private Move lastMove = null;
    private final List<Snapshot> history = new ArrayList<>();
    private final List<String> moveNotations = new ArrayList<>();

    public CheckersEngine() {
        reset();
    }

    public CheckersEngine(CheckersEngine other) {
        this.board = copyBoard(other.board);
        this.currentTurn = other.currentTurn;
        this.quietKingHalfMoves = other.quietKingHalfMoves;
        this.gameState = other.gameState;
        this.lastMove = other.lastMove;
    }

    public static int[][] copyBoard(int[][] src) {
        int[][] dst = new int[8][8];
        for (int r = 0; r < 8; r++) {
            System.arraycopy(src[r], 0, dst[r], 0, 8);
        }
        return dst;
    }

    public void reset() {
        for (int r = 0; r < 8; r++) {
            Arrays.fill(board[r], EMPTY);
        }
        for (int r = 0; r < 3; r++) {
            for (int c = 0; c < 8; c++) {
                if ((r + c) % 2 == 1) {
                    board[r][c] = BLACK_MAN;
                }
            }
        }
        for (int r = 5; r < 8; r++) {
            for (int c = 0; c < 8; c++) {
                if ((r + c) % 2 == 1) {
                    board[r][c] = WHITE_MAN;
                }
            }
        }
        currentTurn = WHITE;
        quietKingHalfMoves = 0;
        gameState = STATE_PLAYING;
        lastMove = null;
        history.clear();
        moveNotations.clear();
    }

    public int getPiece(int r, int c) {
        if (!inBounds(r, c)) return EMPTY;
        return board[r][c];
    }

    public int[][] getBoardCopy() {
        return copyBoard(board);
    }

    public int getCurrentTurn() {
        return currentTurn;
    }

    public int getGameState() {
        return gameState;
    }

    public Move getLastMove() {
        return lastMove;
    }

    public List<String> getMoveNotations() {
        return new ArrayList<>(moveNotations);
    }

    public boolean canUndo() {
        return !history.isEmpty();
    }

    public int getHistorySize() {
        return history.size();
    }

    public int countPieces(int color) {
        int count = 0;
        for (int r = 0; r < 8; r++) {
            for (int c = 0; c < 8; c++) {
                if (isColor(board[r][c], color)) count++;
            }
        }
        return count;
    }

    public int countKings(int color) {
        int target = (color == WHITE) ? WHITE_KING : BLACK_KING;
        int count = 0;
        for (int r = 0; r < 8; r++) {
            for (int c = 0; c < 8; c++) {
                if (board[r][c] == target) count++;
            }
        }
        return count;
    }

    public static boolean inBounds(int r, int c) {
        return r >= 0 && r < 8 && c >= 0 && c < 8;
    }

    public static boolean isDarkSquare(int r, int c) {
        return (r + c) % 2 == 1;
    }

    public static boolean isColor(int piece, int color) {
        return (color == WHITE && piece > 0) || (color == BLACK && piece < 0);
    }

    public static boolean isKing(int piece) {
        return piece == WHITE_KING || piece == BLACK_KING;
    }

    public static boolean isMan(int piece) {
        return piece == WHITE_MAN || piece == BLACK_MAN;
    }

    public List<Move> getLegalMoves() {
        return getLegalMovesForColor(currentTurn);
    }

    public List<Move> getLegalMovesForColor(int color) {
        List<Move> captures = new ArrayList<>();
        for (int r = 0; r < 8; r++) {
            for (int c = 0; c < 8; c++) {
                int p = board[r][c];
                if (isColor(p, color)) {
                    generateCapturesFrom(r, c, p, color, captures);
                }
            }
        }
        if (!captures.isEmpty()) {
            return captures;
        }

        List<Move> quiet = new ArrayList<>();
        for (int r = 0; r < 8; r++) {
            for (int c = 0; c < 8; c++) {
                int p = board[r][c];
                if (isColor(p, color)) {
                    generateQuietMovesFrom(r, c, p, color, quiet);
                }
            }
        }
        return quiet;
    }

    private void generateQuietMovesFrom(int r, int c, int piece, int color, List<Move> out) {
        if (isMan(piece)) {
            int dr = (color == WHITE) ? -1 : 1;
            int[] dcs = {-1, 1};
            for (int dc : dcs) {
                int nr = r + dr;
                int nc = c + dc;
                if (inBounds(nr, nc) && board[nr][nc] == EMPTY) {
                    boolean promo = (color == WHITE && nr == 0) || (color == BLACK && nr == 7);
                    int endP = promo ? (color == WHITE ? WHITE_KING : BLACK_KING) : piece;
                    List<Pos> steps = new ArrayList<>(1);
                    steps.add(new Pos(nr, nc));
                    out.add(new Move(r, c, steps, new ArrayList<>(), promo, endP));
                }
            }
        } else {
            for (int[] d : DIRS) {
                int nr = r + d[0];
                int nc = c + d[1];
                while (inBounds(nr, nc) && board[nr][nc] == EMPTY) {
                    List<Pos> steps = new ArrayList<>(1);
                    steps.add(new Pos(nr, nc));
                    out.add(new Move(r, c, steps, new ArrayList<>(), false, piece));
                    nr += d[0];
                    nc += d[1];
                }
            }
        }
    }

    private void generateCapturesFrom(int startR, int startC, int startPiece, int color, List<Move> out) {
        int[][] sim = copyBoard(board);
        sim[startR][startC] = EMPTY;
        boolean[][] jumped = new boolean[8][8];
        List<Pos> steps = new ArrayList<>();
        List<Pos> captured = new ArrayList<>();
        dfsCapture(sim, jumped, startR, startC, startR, startC, startPiece, color, false, steps, captured, out);
    }

    /**
     * Рекурсивный поиск всех полных цепочек взятий (русские шашки).
     * Возвращает true, если из текущей позиции (r, c) найдено хотя бы одно продолжение взятия.
     */
    private boolean dfsCapture(
            int[][] sim,
            boolean[][] jumped,
            int startR, int startC,
            int r, int c,
            int piece,
            int color,
            boolean alreadyPromoted,
            List<Pos> steps,
            List<Pos> captured,
            List<Move> out) {

        boolean foundAny = false;
        int enemyColor = -color;

        if (isMan(piece)) {
            for (int[] d : DIRS) {
                int mr = r + d[0];
                int mc = c + d[1];
                int lr = r + 2 * d[0];
                int lc = c + 2 * d[1];

                if (inBounds(lr, lc)
                        && isColor(sim[mr][mc], enemyColor)
                        && !jumped[mr][mc]
                        && sim[lr][lc] == EMPTY) {

                    foundAny = true;
                    jumped[mr][mc] = true;
                    steps.add(new Pos(lr, lc));
                    captured.add(new Pos(mr, mc));

                    boolean promoNow = (color == WHITE && lr == 0) || (color == BLACK && lr == 7);
                    int nextPiece = promoNow ? (color == WHITE ? WHITE_KING : BLACK_KING) : piece;
                    boolean nextPromoted = alreadyPromoted || promoNow;

                    boolean continued = dfsCapture(
                            sim, jumped, startR, startC, lr, lc, nextPiece, color, nextPromoted, steps, captured, out);

                    if (!continued) {
                        out.add(new Move(startR, startC, steps, captured, nextPromoted, nextPiece));
                    }

                    steps.remove(steps.size() - 1);
                    captured.remove(captured.size() - 1);
                    jumped[mr][mc] = false;
                }
            }
        } else {
            // Дальнобойная дамка
            for (int[] d : DIRS) {
                int nr = r + d[0];
                int nc = c + d[1];
                while (inBounds(nr, nc) && sim[nr][nc] == EMPTY) {
                    nr += d[0];
                    nc += d[1];
                }
                if (!inBounds(nr, nc)) continue;
                if (!isColor(sim[nr][nc], enemyColor) || jumped[nr][nc]) continue;

                int mr = nr;
                int mc = nc;

                // Собираем все пустые клетки за сбитой фигурой по лучу
                List<Pos> landings = new ArrayList<>();
                int lr = mr + d[0];
                int lc = mc + d[1];
                while (inBounds(lr, lc) && sim[lr][lc] == EMPTY) {
                    landings.add(new Pos(lr, lc));
                    lr += d[0];
                    lc += d[1];
                }

                if (landings.isEmpty()) continue;

                foundAny = true;
                jumped[mr][mc] = true;
                captured.add(new Pos(mr, mc));

                // Проверяем, есть ли продолжение боя с каких-либо клеток посадки
                List<Move> continuationMoves = new ArrayList<>();
                boolean anyLandingContinues = false;

                for (Pos landing : landings) {
                    steps.add(landing);
                    boolean cont = dfsCapture(
                            sim, jumped, startR, startC, landing.row, landing.col,
                            piece, color, alreadyPromoted, steps, captured, continuationMoves);
                    if (cont) {
                        anyLandingContinues = true;
                    }
                    steps.remove(steps.size() - 1);
                }

                if (anyLandingContinues) {
                    // В русских шашках при возможности продолжить бой дамка обязана
                    // встать на клетку, с которой бой продолжается
                    out.addAll(continuationMoves);
                } else {
                    // Иначе можно остановиться на любой пустой клетке за битой шашкой
                    for (Pos landing : landings) {
                        steps.add(landing);
                        out.add(new Move(startR, startC, steps, captured, alreadyPromoted, piece));
                        steps.remove(steps.size() - 1);
                    }
                }

                captured.remove(captured.size() - 1);
                jumped[mr][mc] = false;
            }
        }

        return foundAny;
    }

    public void applyMove(Move move, boolean recordHistory) {
        if (recordHistory) {
            history.add(new Snapshot(board, currentTurn, quietKingHalfMoves, gameState, lastMove));
        }

        int movingPiece = board[move.startRow][move.startCol];
        board[move.startRow][move.startCol] = EMPTY;
        for (Pos cap : move.captured) {
            board[cap.row][cap.col] = EMPTY;
        }
        board[move.getEndRow()][move.getEndCol()] = move.endPiece;

        if (move.isCapture() || isMan(movingPiece)) {
            quietKingHalfMoves = 0;
        } else {
            quietKingHalfMoves++;
        }

        lastMove = move;
        if (recordHistory) {
            moveNotations.add(move.toNotation());
        }

        currentTurn = -currentTurn;
        updateGameState();
    }

    public void applyMoveFast(Move move) {
        applyMove(move, false);
    }

    private void updateGameState() {
        List<Move> nextMoves = getLegalMovesForColor(currentTurn);
        if (nextMoves.isEmpty()) {
            gameState = (currentTurn == WHITE) ? STATE_BLACK_WINS : STATE_WHITE_WINS;
            return;
        }
        if (quietKingHalfMoves >= 30) {
            gameState = STATE_DRAW;
            return;
        }
        gameState = STATE_PLAYING;
    }

    public boolean undo() {
        if (history.isEmpty()) return false;
        Snapshot snap = history.remove(history.size() - 1);
        this.board = copyBoard(snap.board);
        this.currentTurn = snap.currentTurn;
        this.quietKingHalfMoves = snap.quietKingHalfMoves;
        this.gameState = snap.gameState;
        this.lastMove = snap.lastMove;
        if (!moveNotations.isEmpty()) {
            moveNotations.remove(moveNotations.size() - 1);
        }
        return true;
    }

    /**
     * Сериализация текущего состояния доски в строку для сохранения между сессиями.
     */
    public String serializeState() {
        StringBuilder sb = new StringBuilder();
        for (int r = 0; r < 8; r++) {
            for (int c = 0; c < 8; c++) {
                sb.append(board[r][c]);
                if (r < 7 || c < 7) sb.append(',');
            }
        }
        sb.append(';').append(currentTurn);
        sb.append(';').append(quietKingHalfMoves);
        sb.append(';').append(gameState);
        return sb.toString();
    }

    public boolean deserializeState(String data) {
        if (data == null || data.isEmpty()) return false;
        try {
            String[] parts = data.split(";");
            if (parts.length < 4) return false;
            String[] cells = parts[0].split(",");
            if (cells.length != 64) return false;
            int[][] loaded = new int[8][8];
            for (int i = 0; i < 64; i++) {
                loaded[i / 8][i % 8] = Integer.parseInt(cells[i]);
            }
            this.board = loaded;
            this.currentTurn = Integer.parseInt(parts[1]);
            this.quietKingHalfMoves = Integer.parseInt(parts[2]);
            this.gameState = Integer.parseInt(parts[3]);
            this.lastMove = null;
            this.history.clear();
            this.moveNotations.clear();
            updateGameState();
            return true;
        } catch (Exception e) {
            return false;
        }
    }
}
