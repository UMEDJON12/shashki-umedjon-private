package tj.umedjon.checkers;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.GridLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Главный экран игры «Шашки UMEDJON» v1.1.0 (Русские шашки 8x8).
 * Поддерживает выбор цвета своих шашек и шашек соперника из 8 цветов,
 * игру против ИИ (3 уровня) и вдвоём, подсказки, отмену хода, темы и TalkBack/Jieshuo+.
 */
public class MainActivity extends Activity {
    private static final String PREFS_NAME = "shashki_umedjon_prefs";
    private static final String KEY_MODE_AI = "mode_ai";
    private static final String KEY_DIFFICULTY = "difficulty";
    private static final String KEY_HUMAN_COLOR = "human_color";
    private static final String KEY_THEME = "board_theme";
    private static final String KEY_SOUND = "sound_enabled";
    private static final String KEY_COORDS = "show_coords";
    private static final String KEY_BOARD_STATE = "board_state";
    private static final String KEY_WINS = "stat_wins";
    private static final String KEY_LOSSES = "stat_losses";
    private static final String KEY_DRAWS = "stat_draws";
    private static final String KEY_MY_PIECE_STYLE = "my_piece_style";
    private static final String KEY_OPP_PIECE_STYLE = "opp_piece_style";

    private final CheckersEngine engine = new CheckersEngine();
    private final CheckersAI ai = new CheckersAI();
    private final SoundManager sound = new SoundManager();
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private GridLayout boardGrid;
    private final BoardCellView[][] cellViews = new BoardCellView[8][8];

    private TextView tvSubtitle;
    private TextView tvTurnStatus;
    private TextView tvWhiteCount;
    private TextView tvBlackCount;
    private TextView tvHistoryTicker;
    private Button btnUndo;
    private Button btnHint;
    private Button btnNewGame;
    private Button btnSettings;
    private Button btnSoundToggle;
    private Button btnRules;

    // Настройки
    private boolean modeVsAi = true;
    private int aiDifficulty = CheckersAI.DIFFICULTY_MEDIUM;
    private int humanColor = CheckersEngine.WHITE;
    private int boardTheme = BoardCellView.THEME_WOOD;
    private boolean showCoords = true;
    private int myPieceStyle = 0;  // 0 = Белый по умолчанию
    private int oppPieceStyle = 1; // 1 = Чёрный по умолчанию

    // Статистика
    private int statWins = 0;
    private int statLosses = 0;
    private int statDraws = 0;

    // Состояние взаимодействия игрока
    private boolean aiThinking = false;
    private int selectedRow = -1;
    private int selectedCol = -1;
    private List<CheckersEngine.Move> activeChainMoves = new ArrayList<>();
    private int chainStepIndex = 0;
    private int previewPiece = CheckersEngine.EMPTY;
    private int previewRow = -1;
    private int previewCol = -1;
    private CheckersEngine.Move hintMove = null;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        bindViews();
        loadPreferences();
        buildBoardGrid();
        setupListeners();
        refreshAllUI();

        if (isAiTurnNow()) {
            scheduleAiMove();
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        savePreferences();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        executor.shutdownNow();
    }

    private void bindViews() {
        boardGrid = findViewById(R.id.boardGrid);
        tvSubtitle = findViewById(R.id.tvSubtitle);
        tvTurnStatus = findViewById(R.id.tvTurnStatus);
        tvWhiteCount = findViewById(R.id.tvWhiteCount);
        tvBlackCount = findViewById(R.id.tvBlackCount);
        tvHistoryTicker = findViewById(R.id.tvHistoryTicker);
        btnUndo = findViewById(R.id.btnUndo);
        btnHint = findViewById(R.id.btnHint);
        btnNewGame = findViewById(R.id.btnNewGame);
        btnSettings = findViewById(R.id.btnSettings);
        btnSoundToggle = findViewById(R.id.btnSoundToggle);
        btnRules = findViewById(R.id.btnRules);
    }

    private void loadPreferences() {
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        modeVsAi = prefs.getBoolean(KEY_MODE_AI, true);
        aiDifficulty = prefs.getInt(KEY_DIFFICULTY, CheckersAI.DIFFICULTY_MEDIUM);
        humanColor = prefs.getInt(KEY_HUMAN_COLOR, CheckersEngine.WHITE);
        boardTheme = prefs.getInt(KEY_THEME, BoardCellView.THEME_WOOD);
        sound.setEnabled(prefs.getBoolean(KEY_SOUND, true));
        showCoords = prefs.getBoolean(KEY_COORDS, true);
        myPieceStyle = BoardCellView.clampStyle(prefs.getInt(KEY_MY_PIECE_STYLE, 0));
        oppPieceStyle = BoardCellView.clampStyle(prefs.getInt(KEY_OPP_PIECE_STYLE, 1));
        if (myPieceStyle == oppPieceStyle) {
            oppPieceStyle = (myPieceStyle == 0) ? 1 : 0;
        }
        statWins = prefs.getInt(KEY_WINS, 0);
        statLosses = prefs.getInt(KEY_LOSSES, 0);
        statDraws = prefs.getInt(KEY_DRAWS, 0);

        String savedBoard = prefs.getString(KEY_BOARD_STATE, null);
        if (savedBoard != null && !engine.deserializeState(savedBoard)) {
            engine.reset();
        }
    }

    private void savePreferences() {
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        prefs.edit()
                .putBoolean(KEY_MODE_AI, modeVsAi)
                .putInt(KEY_DIFFICULTY, aiDifficulty)
                .putInt(KEY_HUMAN_COLOR, humanColor)
                .putInt(KEY_THEME, boardTheme)
                .putBoolean(KEY_SOUND, sound.isEnabled())
                .putBoolean(KEY_COORDS, showCoords)
                .putInt(KEY_MY_PIECE_STYLE, myPieceStyle)
                .putInt(KEY_OPP_PIECE_STYLE, oppPieceStyle)
                .putInt(KEY_WINS, statWins)
                .putInt(KEY_LOSSES, statLosses)
                .putInt(KEY_DRAWS, statDraws)
                .putString(KEY_BOARD_STATE, engine.serializeState())
                .apply();
    }

    private int getWhiteSideStyle() {
        if (modeVsAi && humanColor == CheckersEngine.BLACK) {
            return oppPieceStyle;
        }
        return myPieceStyle;
    }

    private int getBlackSideStyle() {
        if (modeVsAi && humanColor == CheckersEngine.BLACK) {
            return myPieceStyle;
        }
        return oppPieceStyle;
    }

    private boolean isBoardFlipped() {
        return modeVsAi && humanColor == CheckersEngine.BLACK;
    }

    private void buildBoardGrid() {
        boardGrid.removeAllViews();
        boardGrid.setRowCount(8);
        boardGrid.setColumnCount(8);

        boolean flipped = isBoardFlipped();
        int wStyle = getWhiteSideStyle();
        int bStyle = getBlackSideStyle();

        for (int visualR = 0; visualR < 8; visualR++) {
            for (int visualC = 0; visualC < 8; visualC++) {
                final int logicR = flipped ? (7 - visualR) : visualR;
                final int logicC = flipped ? (7 - visualC) : visualC;

                BoardCellView cell = new BoardCellView(this, logicR, logicC);
                cell.setTheme(boardTheme);
                cell.setPieceStyles(wStyle, bStyle);
                cell.setShowCoords(showCoords);

                String rankLabel = (visualC == 0) ? String.valueOf(8 - logicR) : null;
                String fileLabel = (visualR == 7) ? String.valueOf((char) ('a' + logicC)) : null;
                cell.setLabels(rankLabel, fileLabel);

                GridLayout.LayoutParams lp = new GridLayout.LayoutParams(
                        GridLayout.spec(visualR, 1f),
                        GridLayout.spec(visualC, 1f));
                lp.width = 0;
                lp.height = GridLayout.LayoutParams.WRAP_CONTENT;
                cell.setLayoutParams(lp);

                cell.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        onCellClicked(logicR, logicC);
                    }
                });

                cellViews[logicR][logicC] = cell;
                boardGrid.addView(cell);
            }
        }
    }

    private void setupListeners() {
        btnUndo.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                onUndoClicked();
            }
        });

        btnHint.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                onHintClicked();
            }
        });

        btnNewGame.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                confirmNewGame();
            }
        });

        btnSettings.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showSettingsDialog();
            }
        });

        btnSoundToggle.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                boolean next = !sound.isEnabled();
                sound.setEnabled(next);
                updateSoundButton();
                if (next) sound.playSelect();
                announce(next ? "Звук включён" : "Звук выключен");
                savePreferences();
            }
        });

        btnRules.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showRulesDialog();
            }
        });

        tvHistoryTicker.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showHistoryDialog();
            }
        });
    }

    private boolean isAiTurnNow() {
        return modeVsAi
                && engine.getGameState() == CheckersEngine.STATE_PLAYING
                && engine.getCurrentTurn() != humanColor;
    }

    private void clearSelection() {
        selectedRow = -1;
        selectedCol = -1;
        activeChainMoves.clear();
        chainStepIndex = 0;
        previewPiece = CheckersEngine.EMPTY;
        previewRow = -1;
        previewCol = -1;
    }

    private void onCellClicked(int r, int c) {
        if (aiThinking || engine.getGameState() != CheckersEngine.STATE_PLAYING) {
            return;
        }
        if (isAiTurnNow()) {
            return;
        }

        hintMove = null;
        List<CheckersEngine.Move> allLegal = engine.getLegalMoves();

        if (!activeChainMoves.isEmpty() && chainStepIndex > 0) {
            handleChainStepTap(r, c);
            return;
        }

        if (!activeChainMoves.isEmpty()) {
            if (isValidTargetForCurrentStep(r, c)) {
                handleChainStepTap(r, c);
                return;
            }
        }

        int piece = engine.getPiece(r, c);
        if (CheckersEngine.isColor(piece, engine.getCurrentTurn())) {
            List<CheckersEngine.Move> movesFromSquare = new ArrayList<>();
            for (CheckersEngine.Move m : allLegal) {
                if (m.startRow == r && m.startCol == c) {
                    movesFromSquare.add(m);
                }
            }

            if (!movesFromSquare.isEmpty()) {
                selectedRow = r;
                selectedCol = c;
                activeChainMoves = movesFromSquare;
                chainStepIndex = 0;
                previewPiece = piece;
                previewRow = r;
                previewCol = c;
                sound.playSelect();
                refreshBoardCells();

                String coord = new CheckersEngine.Pos(r, c).toSpokenCoord();
                boolean isCap = movesFromSquare.get(0).isCapture();
                announce("Выбрана клетка " + coord + (isCap ? ". Доступно взятие" : ". Выберите клетку для хода"));
            } else {
                boolean hasCaptureElsewhere = !allLegal.isEmpty() && allLegal.get(0).isCapture();
                clearSelection();
                refreshBoardCells();
                if (hasCaptureElsewhere) {
                    announce("Обязательное взятие! Выберите подсвеченную фигуру, которая может бить");
                } else {
                    announce("У этой фигуры нет доступных ходов");
                }
            }
        } else {
            clearSelection();
            refreshBoardCells();
        }
    }

    private boolean isValidTargetForCurrentStep(int r, int c) {
        for (CheckersEngine.Move m : activeChainMoves) {
            if (chainStepIndex < m.steps.size()) {
                CheckersEngine.Pos step = m.steps.get(chainStepIndex);
                if (step.row == r && step.col == c) {
                    return true;
                }
            }
        }
        return false;
    }

    private void handleChainStepTap(int r, int c) {
        List<CheckersEngine.Move> matching = new ArrayList<>();
        for (CheckersEngine.Move m : activeChainMoves) {
            if (chainStepIndex < m.steps.size()) {
                CheckersEngine.Pos step = m.steps.get(chainStepIndex);
                if (step.row == r && step.col == c) {
                    matching.add(m);
                }
            }
        }

        if (matching.isEmpty()) {
            announce("Продолжите серию взятия на подсвеченную клетку");
            return;
        }

        CheckersEngine.Move completedMove = null;
        for (CheckersEngine.Move m : matching) {
            if (m.steps.size() == chainStepIndex + 1) {
                completedMove = m;
                break;
            }
        }

        if (completedMove != null) {
            executeMoveAndProceed(completedMove, false);
        } else {
            activeChainMoves = matching;
            chainStepIndex++;
            previewRow = r;
            previewCol = c;
            if (previewPiece == CheckersEngine.WHITE_MAN && r == 0) {
                previewPiece = CheckersEngine.WHITE_KING;
                sound.playKing();
            } else if (previewPiece == CheckersEngine.BLACK_MAN && r == 7) {
                previewPiece = CheckersEngine.BLACK_KING;
                sound.playKing();
            } else {
                sound.playCapture();
            }
            refreshBoardCells();
            String coord = new CheckersEngine.Pos(r, c).toSpokenCoord();
            announce("Промежуточное взятие на " + coord + ". Продолжайте бить");
        }
    }

    private void executeMoveAndProceed(CheckersEngine.Move move, boolean byAi) {
        int moverColor = engine.getCurrentTurn();
        engine.applyMove(move, true);
        clearSelection();
        hintMove = null;

        if (move.promoted) {
            sound.playKing();
        } else if (move.isCapture()) {
            sound.playCapture();
        } else {
            sound.playMove();
        }

        refreshAllUI();
        savePreferences();

        int moverStyle = (moverColor == CheckersEngine.WHITE) ? getWhiteSideStyle() : getBlackSideStyle();
        String actor = byAi ? "Соперник пошёл " : (BoardCellView.PIECE_COLOR_PLURAL[moverStyle] + ": ");
        String spoken = actor + move.toNotation().replace(":", " бьёт ").replace("-", " на ").replace("★", ", превращение в дамку");

        int state = engine.getGameState();
        if (state != CheckersEngine.STATE_PLAYING) {
            handleGameOver(state, spoken);
        } else {
            announce(spoken);
            if (isAiTurnNow()) {
                scheduleAiMove();
            }
        }
    }

    private void scheduleAiMove() {
        aiThinking = true;
        refreshStatusBanner();

        final CheckersEngine snapshot = new CheckersEngine(engine);
        final int diff = aiDifficulty;

        executor.execute(new Runnable() {
            @Override
            public void run() {
                long startMs = System.currentTimeMillis();
                final CheckersEngine.Move best = ai.chooseBestMove(snapshot, diff);
                long elapsed = System.currentTimeMillis() - startMs;
                long delay = Math.max(0, 380 - elapsed);

                mainHandler.postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        aiThinking = false;
                        if (isFinishing() || engine.getGameState() != CheckersEngine.STATE_PLAYING) {
                            return;
                        }
                        if (best != null && isAiTurnNow()) {
                            executeMoveAndProceed(best, true);
                        } else {
                            refreshAllUI();
                        }
                    }
                }, delay);
            }
        });
    }

    private void handleGameOver(int state, String lastMoveSpoken) {
        String title;
        String message;
        String wGen = BoardCellView.PIECE_COLOR_GENITIVE[getWhiteSideStyle()];
        String bGen = BoardCellView.PIECE_COLOR_GENITIVE[getBlackSideStyle()];

        if (state == CheckersEngine.STATE_DRAW) {
            title = "Ничья!";
            message = "Партия завершилась вничью (30 полуходов дамок без взятий).";
            statDraws++;
            sound.playMove();
        } else if (state == CheckersEngine.STATE_WHITE_WINS) {
            title = "Победа " + wGen + "!";
            if (modeVsAi) {
                if (humanColor == CheckersEngine.WHITE) {
                    message = "Поздравляем! Вы победили соперника.";
                    statWins++;
                    sound.playWin();
                } else {
                    message = "Компьютер победил в этой партии. Попробуйте реванш!";
                    statLosses++;
                    sound.playLose();
                }
            } else {
                message = BoardCellView.PIECE_COLOR_PLURAL[getWhiteSideStyle()] + " одержали победу!";
                sound.playWin();
            }
        } else {
            title = "Победа " + bGen + "!";
            if (modeVsAi) {
                if (humanColor == CheckersEngine.BLACK) {
                    message = "Поздравляем! Вы победили соперника.";
                    statWins++;
                    sound.playWin();
                } else {
                    message = "Компьютер победил в этой партии. Попробуйте реванш!";
                    statLosses++;
                    sound.playLose();
                }
            } else {
                message = BoardCellView.PIECE_COLOR_PLURAL[getBlackSideStyle()] + " одержали победу!";
                sound.playWin();
            }
        }

        savePreferences();
        announce(lastMoveSpoken + ". " + title + " " + message);

        new AlertDialog.Builder(this)
                .setTitle(title)
                .setMessage(message + "\n\nСтатистика (против ИИ):\nПобеды: " + statWins
                        + "  •  Поражения: " + statLosses
                        + "  •  Ничьи: " + statDraws)
                .setPositiveButton("Новая игра", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        startNewGame();
                    }
                })
                .setNegativeButton("Посмотреть доску", null)
                .show();
    }

    private void onUndoClicked() {
        if (aiThinking || !engine.canUndo()) {
            announce("Нет ходов для отмены");
            return;
        }
        clearSelection();
        hintMove = null;

        if (modeVsAi) {
            engine.undo();
            if (engine.getCurrentTurn() != humanColor && engine.canUndo()) {
                engine.undo();
            }
        } else {
            engine.undo();
        }

        sound.playSelect();
        refreshAllUI();
        savePreferences();
        announce("Ход отменён");
    }

    private void onHintClicked() {
        if (aiThinking || engine.getGameState() != CheckersEngine.STATE_PLAYING || isAiTurnNow()) {
            return;
        }
        btnHint.setEnabled(false);
        final CheckersEngine snapshot = new CheckersEngine(engine);

        executor.execute(new Runnable() {
            @Override
            public void run() {
                final CheckersEngine.Move best = ai.chooseBestMove(snapshot, CheckersAI.DIFFICULTY_HARD);
                mainHandler.post(new Runnable() {
                    @Override
                    public void run() {
                        btnHint.setEnabled(true);
                        if (isFinishing() || best == null) return;
                        hintMove = best;
                        refreshBoardCells();
                        sound.playSelect();
                        String from = new CheckersEngine.Pos(best.startRow, best.startCol).toSpokenCoord();
                        String to = new CheckersEngine.Pos(best.getEndRow(), best.getEndCol()).toSpokenCoord();
                        announce("Подсказка: ходите с " + from + " на " + to);
                    }
                });
            }
        });
    }

    private void confirmNewGame() {
        if (engine.getHistorySize() == 0) {
            startNewGame();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("Новая игра")
                .setMessage("Начать новую партию с начала?")
                .setPositiveButton("Начать", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        startNewGame();
                    }
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    private void startNewGame() {
        aiThinking = false;
        clearSelection();
        hintMove = null;
        engine.reset();
        buildBoardGrid();
        refreshAllUI();
        savePreferences();
        sound.playSelect();
        String firstPlural = BoardCellView.PIECE_COLOR_PLURAL[getWhiteSideStyle()];
        announce("Начата новая партия. Первыми ходят " + firstPlural.toLowerCase());
        if (isAiTurnNow()) {
            scheduleAiMove();
        }
    }

    private void showSettingsDialog() {
        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (18 * getResources().getDisplayMetrics().density);
        container.setPadding(pad, pad / 2, pad, pad / 2);

        final String[] modes = {"Против ИИ (компьютера)", "Два игрока (на одном экране)"};
        final String[] diffs = {"Лёгкий (Новичок)", "Средний (Любитель)", "Сложный (Мастер)"};
        final String[] sides = {"Первым ходом (вы начинаете)", "Вторым ходом (ИИ начинает)"};
        final String[] themes = {"Дерево (Классика)", "Изумруд", "Графит"};
        final String[] colorNames = BoardCellView.PIECE_COLOR_NAMES;

        final boolean[] tempModeAi = {modeVsAi};
        final int[] tempDiff = {aiDifficulty};
        final int[] tempHumanColor = {humanColor};
        final int[] tempMyStyle = {myPieceStyle};
        final int[] tempOppStyle = {oppPieceStyle};
        final int[] tempTheme = {boardTheme};
        final boolean[] tempCoords = {showCoords};

        addSettingButton(container, "Режим: " + (tempModeAi[0] ? modes[0] : modes[1]), new View.OnClickListener() {
            @Override
            public void onClick(final View v) {
                new AlertDialog.Builder(MainActivity.this)
                        .setTitle("Выберите режим игры")
                        .setSingleChoiceItems(modes, tempModeAi[0] ? 0 : 1, new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface d, int which) {
                                tempModeAi[0] = (which == 0);
                                ((Button) v).setText("Режим: " + modes[which]);
                                d.dismiss();
                            }
                        }).show();
            }
        });

        addSettingButton(container, "Сложность ИИ: " + diffs[tempDiff[0]], new View.OnClickListener() {
            @Override
            public void onClick(final View v) {
                new AlertDialog.Builder(MainActivity.this)
                        .setTitle("Сложность соперника")
                        .setSingleChoiceItems(diffs, tempDiff[0], new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface d, int which) {
                                tempDiff[0] = which;
                                ((Button) v).setText("Сложность ИИ: " + diffs[which]);
                                d.dismiss();
                            }
                        }).show();
            }
        });

        addSettingButton(container, "Очерёдность (против ИИ): " + (tempHumanColor[0] == CheckersEngine.WHITE ? sides[0] : sides[1]), new View.OnClickListener() {
            @Override
            public void onClick(final View v) {
                new AlertDialog.Builder(MainActivity.this)
                        .setTitle("Кто ходит первым")
                        .setSingleChoiceItems(sides, tempHumanColor[0] == CheckersEngine.WHITE ? 0 : 1, new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface d, int which) {
                                tempHumanColor[0] = (which == 0) ? CheckersEngine.WHITE : CheckersEngine.BLACK;
                                ((Button) v).setText("Очерёдность (против ИИ): " + sides[which]);
                                d.dismiss();
                            }
                        }).show();
            }
        });

        final Button btnMyColor = addSettingButton(container, "Цвет ваших шашек: " + colorNames[tempMyStyle[0]], null);
        final Button btnOppColor = addSettingButton(container, "Цвет шашек соперника: " + colorNames[tempOppStyle[0]], null);

        btnMyColor.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                new AlertDialog.Builder(MainActivity.this)
                        .setTitle("Выберите цвет ваших шашек")
                        .setSingleChoiceItems(colorNames, tempMyStyle[0], new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface d, int which) {
                                if (which == tempOppStyle[0]) {
                                    // Автоматически меняем цвета местами, чтобы шашки не сливались
                                    tempOppStyle[0] = tempMyStyle[0];
                                    btnOppColor.setText("Цвет шашек соперника: " + colorNames[tempOppStyle[0]]);
                                }
                                tempMyStyle[0] = which;
                                btnMyColor.setText("Цвет ваших шашек: " + colorNames[tempMyStyle[0]]);
                                d.dismiss();
                            }
                        }).show();
            }
        });

        btnOppColor.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                new AlertDialog.Builder(MainActivity.this)
                        .setTitle("Выберите цвет шашек соперника")
                        .setSingleChoiceItems(colorNames, tempOppStyle[0], new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface d, int which) {
                                if (which == tempMyStyle[0]) {
                                    tempMyStyle[0] = tempOppStyle[0];
                                    btnMyColor.setText("Цвет ваших шашек: " + colorNames[tempMyStyle[0]]);
                                }
                                tempOppStyle[0] = which;
                                btnOppColor.setText("Цвет шашек соперника: " + colorNames[tempOppStyle[0]]);
                                d.dismiss();
                            }
                        }).show();
            }
        });

        addSettingButton(container, "Тема доски: " + themes[tempTheme[0]], new View.OnClickListener() {
            @Override
            public void onClick(final View v) {
                new AlertDialog.Builder(MainActivity.this)
                        .setTitle("Оформление доски")
                        .setSingleChoiceItems(themes, tempTheme[0], new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface d, int which) {
                                tempTheme[0] = which;
                                ((Button) v).setText("Тема доски: " + themes[which]);
                                d.dismiss();
                            }
                        }).show();
            }
        });

        addSettingButton(container, "Координаты A–H / 1–8: " + (tempCoords[0] ? "Вкл" : "Выкл"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                tempCoords[0] = !tempCoords[0];
                ((Button) v).setText("Координаты A–H / 1–8: " + (tempCoords[0] ? "Вкл" : "Выкл"));
            }
        });

        ScrollView scroll = new ScrollView(this);
        scroll.addView(container);

        new AlertDialog.Builder(this)
                .setTitle("Настройки игры")
                .setView(scroll)
                .setPositiveButton("Применить", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        boolean needRestart = (modeVsAi != tempModeAi[0]) || (humanColor != tempHumanColor[0]);
                        modeVsAi = tempModeAi[0];
                        aiDifficulty = tempDiff[0];
                        humanColor = tempHumanColor[0];
                        myPieceStyle = tempMyStyle[0];
                        oppPieceStyle = tempOppStyle[0];
                        boardTheme = tempTheme[0];
                        showCoords = tempCoords[0];

                        savePreferences();
                        if (needRestart) {
                            startNewGame();
                        } else {
                            buildBoardGrid();
                            refreshAllUI();
                            announce("Настройки применены. Ваши шашки: "
                                    + colorNames[myPieceStyle] + ", соперника: " + colorNames[oppPieceStyle]);
                        }
                    }
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    private Button addSettingButton(LinearLayout parent, String text, View.OnClickListener listener) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = (int) (8 * getResources().getDisplayMetrics().density);
        b.setLayoutParams(lp);
        if (listener != null) {
            b.setOnClickListener(listener);
        }
        parent.addView(b);
        return b;
    }

    private void showHistoryDialog() {
        List<String> notations = engine.getMoveNotations();
        StringBuilder sb = new StringBuilder();
        if (notations.isEmpty()) {
            sb.append("Ходов пока не сделано.");
        } else {
            for (int i = 0; i < notations.size(); i++) {
                if (i % 2 == 0) {
                    sb.append((i / 2 + 1)).append(". ").append(notations.get(i));
                } else {
                    sb.append("   ").append(notations.get(i)).append("\n");
                }
            }
        }
        new AlertDialog.Builder(this)
                .setTitle("История ходов")
                .setMessage(sb.toString())
                .setPositiveButton("Закрыть", null)
                .show();
    }

    private void showRulesDialog() {
        String text = "Правила русских шашек (8×8):\n\n"
                + "• Шашки ходят по тёмным клеткам на одну клетку по диагонали вперёд.\n"
                + "• Взятие обязательно! Простая шашка может бить как вперёд, так и назад.\n"
                + "• Множественное взятие выполняется подряд за один ход, пока возможно продолжение боя.\n"
                + "• Достигнув противоположного края доски, шашка становится дамкой (с короной). Если превращение произошло в процессе боя, дамка сразу продолжает бить по правилам дамки.\n"
                + "• Дамка ходит и бьёт по диагонали на любое количество свободных клеток.\n"
                + "• В Настройках можно выбрать цвет ваших шашек и цвет шашек соперника (8 вариантов).\n\n"
                + "Статистика против ИИ:\n"
                + "Победы: " + statWins + " • Поражения: " + statLosses + " • Ничьи: " + statDraws + "\n\n"
                + "Разработчик: UMEDJON • Версия 1.1.0";

        new AlertDialog.Builder(this)
                .setTitle("Правила и о приложении")
                .setMessage(text)
                .setPositiveButton("Понятно", null)
                .show();
    }

    private void refreshAllUI() {
        updateSubtitle();
        updateSoundButton();
        refreshStatusBanner();
        refreshCounters();
        refreshHistoryTicker();
        refreshBoardCells();
        btnUndo.setEnabled(engine.canUndo() && !aiThinking);
    }

    private void updateSubtitle() {
        if (modeVsAi) {
            String diffName = (aiDifficulty == CheckersAI.DIFFICULTY_EASY) ? "Лёгкий"
                    : (aiDifficulty == CheckersAI.DIFFICULTY_MEDIUM ? "Средний" : "Сложный");
            tvSubtitle.setText("Русские шашки • Против ИИ (" + diffName + ")");
        } else {
            tvSubtitle.setText("Русские шашки • Два игрока");
        }
    }

    private void updateSoundButton() {
        btnSoundToggle.setText(sound.isEnabled() ? "Звук: Вкл" : "Звук: Выкл");
    }

    private void refreshStatusBanner() {
        int state = engine.getGameState();
        String wGen = BoardCellView.PIECE_COLOR_GENITIVE[getWhiteSideStyle()];
        String bGen = BoardCellView.PIECE_COLOR_GENITIVE[getBlackSideStyle()];

        if (state == CheckersEngine.STATE_WHITE_WINS) {
            tvTurnStatus.setText("Победа " + wGen + "!");
            tvTurnStatus.setTextColor(Color.parseColor("#A5D6A7"));
            return;
        }
        if (state == CheckersEngine.STATE_BLACK_WINS) {
            tvTurnStatus.setText("Победа " + bGen + "!");
            tvTurnStatus.setTextColor(Color.parseColor("#FFAB91"));
            return;
        }
        if (state == CheckersEngine.STATE_DRAW) {
            tvTurnStatus.setText("Ничья");
            tvTurnStatus.setTextColor(Color.parseColor("#FFE082"));
            return;
        }
        if (aiThinking) {
            tvTurnStatus.setText("ИИ обдумывает ход...");
            tvTurnStatus.setTextColor(Color.parseColor("#80DEEA"));
            return;
        }

        List<CheckersEngine.Move> legal = engine.getLegalMoves();
        boolean mustCapture = !legal.isEmpty() && legal.get(0).isCapture();
        String turnText = (engine.getCurrentTurn() == CheckersEngine.WHITE)
                ? ("Ход " + wGen) : ("Ход " + bGen);
        if (mustCapture) {
            turnText += " • Обязательное взятие!";
            tvTurnStatus.setTextColor(Color.parseColor("#FFCC80"));
        } else {
            tvTurnStatus.setTextColor(Color.parseColor("#FFFFFF"));
        }
        tvTurnStatus.setText(turnText);
    }

    private void refreshCounters() {
        int wTotal = engine.countPieces(CheckersEngine.WHITE);
        int wKings = engine.countKings(CheckersEngine.WHITE);
        int bTotal = engine.countPieces(CheckersEngine.BLACK);
        int bKings = engine.countKings(CheckersEngine.BLACK);

        String wName = BoardCellView.PIECE_COLOR_PLURAL[getWhiteSideStyle()];
        String bName = BoardCellView.PIECE_COLOR_PLURAL[getBlackSideStyle()];

        tvWhiteCount.setText(wName + ": " + wTotal + (wKings > 0 ? " (★" + wKings + ")" : ""));
        tvBlackCount.setText(bName + ": " + bTotal + (bKings > 0 ? " (★" + bKings + ")" : ""));
    }

    private void refreshHistoryTicker() {
        List<String> notations = engine.getMoveNotations();
        if (notations.isEmpty()) {
            tvHistoryTicker.setText("История ходов: партия началась (нажмите, чтобы открыть)");
            return;
        }
        int start = Math.max(0, notations.size() - 4);
        StringBuilder sb = new StringBuilder("Ходы: ");
        for (int i = start; i < notations.size(); i++) {
            if (i > start) sb.append("  •  ");
            sb.append(notations.get(i));
        }
        tvHistoryTicker.setText(sb.toString());
    }

    private void refreshBoardCells() {
        List<CheckersEngine.Move> allLegal = engine.getLegalMoves();
        boolean mustCapture = !allLegal.isEmpty() && allLegal.get(0).isCapture();

        Set<CheckersEngine.Pos> mandatoryPieces = new HashSet<>();
        if (mustCapture && !isAiTurnNow() && engine.getGameState() == CheckersEngine.STATE_PLAYING) {
            for (CheckersEngine.Move m : allLegal) {
                mandatoryPieces.add(new CheckersEngine.Pos(m.startRow, m.startCol));
            }
        }

        Set<CheckersEngine.Pos> targetMoves = new HashSet<>();
        Set<CheckersEngine.Pos> targetCaptures = new HashSet<>();
        for (CheckersEngine.Move m : activeChainMoves) {
            if (chainStepIndex < m.steps.size()) {
                CheckersEngine.Pos step = m.steps.get(chainStepIndex);
                if (m.isCapture()) {
                    targetCaptures.add(step);
                } else {
                    targetMoves.add(step);
                }
            }
        }

        CheckersEngine.Move last = engine.getLastMove();

        for (int r = 0; r < 8; r++) {
            for (int c = 0; c < 8; c++) {
                int displayPiece = engine.getPiece(r, c);

                if (chainStepIndex > 0) {
                    if (r == selectedRow && c == selectedCol) {
                        displayPiece = CheckersEngine.EMPTY;
                    } else if (r == previewRow && c == previewCol) {
                        displayPiece = previewPiece;
                    }
                }

                CheckersEngine.Pos pos = new CheckersEngine.Pos(r, c);
                boolean isSel = (chainStepIndex > 0)
                        ? (r == previewRow && c == previewCol)
                        : (r == selectedRow && c == selectedCol);

                boolean isLast = (last != null)
                        && ((r == last.startRow && c == last.startCol)
                        || (r == last.getEndRow() && c == last.getEndCol()));

                boolean isHintSrc = (hintMove != null && r == hintMove.startRow && c == hintMove.startCol);
                boolean isHintDst = (hintMove != null && r == hintMove.getEndRow() && c == hintMove.getEndCol());

                cellViews[r][c].updateState(
                        displayPiece,
                        isSel,
                        targetMoves.contains(pos),
                        targetCaptures.contains(pos),
                        mandatoryPieces.contains(pos),
                        isLast,
                        isHintSrc,
                        isHintDst
                );
            }
        }
    }

    private void announce(String message) {
        if (tvTurnStatus != null) {
            tvTurnStatus.announceForAccessibility(message);
        }
    }
}
