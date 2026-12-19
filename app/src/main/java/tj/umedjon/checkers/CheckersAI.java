package tj.umedjon.checkers;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Random;

/**
 * Искусственный интеллект для русских шашек на базе алгоритма
 * Минимакс с альфа-бета отсечением и позиционной оценкой.
 */
public class CheckersAI {
    public static final int DIFFICULTY_EASY = 0;
    public static final int DIFFICULTY_MEDIUM = 1;
    public static final int DIFFICULTY_HARD = 2;

    private static final int INF = 1_000_000;
    private final Random random = new Random();

    public CheckersEngine.Move chooseBestMove(CheckersEngine engine, int difficulty) {
        List<CheckersEngine.Move> legalMoves = engine.getLegalMoves();
        if (legalMoves.isEmpty()) return null;
        if (legalMoves.size() == 1) return legalMoves.get(0);

        int depth;
        if (difficulty == DIFFICULTY_EASY) {
            depth = 1;
        } else if (difficulty == DIFFICULTY_MEDIUM) {
            depth = 3;
        } else {
            depth = 5;
        }

        int aiColor = engine.getCurrentTurn();
        orderMoves(legalMoves);

        List<CheckersEngine.Move> bestMoves = new ArrayList<>();
        int bestScore = -INF;

        for (CheckersEngine.Move move : legalMoves) {
            CheckersEngine next = new CheckersEngine(engine);
            next.applyMoveFast(move);

            int score = -negamax(next, depth - 1, -INF, INF, -aiColor);

            // Лёгкий шум на лёгком уровне, чтобы партии были разнообразными
            if (difficulty == DIFFICULTY_EASY) {
                score += random.nextInt(45) - 22;
            } else if (difficulty == DIFFICULTY_MEDIUM) {
                score += random.nextInt(9) - 4;
            }

            if (score > bestScore) {
                bestScore = score;
                bestMoves.clear();
                bestMoves.add(move);
            } else if (score == bestScore) {
                bestMoves.add(move);
            }
        }

        return bestMoves.get(random.nextInt(bestMoves.size()));
    }

    private int negamax(CheckersEngine engine, int depth, int alpha, int beta, int color) {
        int state = engine.getGameState();
        if (state != CheckersEngine.STATE_PLAYING) {
            if (state == CheckersEngine.STATE_DRAW) return 0;
            boolean colorWon = (state == CheckersEngine.STATE_WHITE_WINS && color == CheckersEngine.WHITE)
                    || (state == CheckersEngine.STATE_BLACK_WINS && color == CheckersEngine.BLACK);
            return colorWon ? (500_000 + depth * 100) : (-500_000 - depth * 100);
        }

        if (depth <= 0) {
            return evaluate(engine, color);
        }

        List<CheckersEngine.Move> moves = engine.getLegalMoves();
        if (moves.isEmpty()) {
            return -500_000 - depth * 100;
        }

        orderMoves(moves);

        int best = -INF;
        for (CheckersEngine.Move move : moves) {
            CheckersEngine next = new CheckersEngine(engine);
            next.applyMoveFast(move);

            // Продление глубины на 1 полуход при взятии (чтобы не зевать серии ударов)
            int nextDepth = (depth == 1 && move.isCapture()) ? 1 : (depth - 1);
            int val = -negamax(next, nextDepth, -beta, -alpha, -color);

            if (val > best) best = val;
            if (val > alpha) alpha = val;
            if (alpha >= beta) break;
        }
        return best;
    }

    private void orderMoves(List<CheckersEngine.Move> moves) {
        Collections.sort(moves, new Comparator<CheckersEngine.Move>() {
            @Override
            public int compare(CheckersEngine.Move a, CheckersEngine.Move b) {
                int scoreA = a.captured.size() * 100 + (a.promoted ? 80 : 0);
                int scoreB = b.captured.size() * 100 + (b.promoted ? 80 : 0);
                return Integer.compare(scoreB, scoreA);
            }
        });
    }

    private int evaluate(CheckersEngine engine, int perspectiveColor) {
        int whiteScore = 0;
        int blackScore = 0;

        for (int r = 0; r < 8; r++) {
            for (int c = 0; c < 8; c++) {
                int p = engine.getPiece(r, c);
                if (p == CheckersEngine.EMPTY) continue;

                boolean isCenter = (c >= 2 && c <= 5 && r >= 2 && r <= 5);
                boolean isEdge = (c == 0 || c == 7);

                if (p == CheckersEngine.WHITE_MAN) {
                    int val = 100;
                    val += (7 - r) * 6;            // Продвижение к дамкам
                    if (isCenter) val += 12;       // Контроль центра
                    if (r == 7) val += 10;         // Защита «золотой» последней линии
                    if (isEdge) val -= 4;
                    whiteScore += val;
                } else if (p == CheckersEngine.WHITE_KING) {
                    int val = 330;
                    if (isCenter) val += 22;       // Контроль большой дороги
                    if (r + c == 7) val += 14;     // Главная диагональ a1-h8
                    whiteScore += val;
                } else if (p == CheckersEngine.BLACK_MAN) {
                    int val = 100;
                    val += r * 6;
                    if (isCenter) val += 12;
                    if (r == 0) val += 10;
                    if (isEdge) val -= 4;
                    blackScore += val;
                } else if (p == CheckersEngine.BLACK_KING) {
                    int val = 330;
                    if (isCenter) val += 22;
                    if (r + c == 7) val += 14;
                    blackScore += val;
                }
            }
        }

        int diff = whiteScore - blackScore;
        return (perspectiveColor == CheckersEngine.WHITE) ? diff : -diff;
    }
}
