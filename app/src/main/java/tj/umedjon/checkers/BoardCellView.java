package tj.umedjon.checkers;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.view.View;

/**
 * Отдельная интерактивная клетка шашечной доски 8x8.
 * Поддерживает выбор цвета шашек игрока и соперника из 8 контрастных цветов,
 * темы доски и полную доступность для TalkBack и Jieshuo+.
 */
public class BoardCellView extends View {
    public static final int THEME_WOOD = 0;
    public static final int THEME_EMERALD = 1;
    public static final int THEME_CLASSIC = 2;

    // 8 вариантов цвета шашек: {centerColor, edgeColor, outerRing, innerRing, crownFill, crownStroke}
    public static final String[] PIECE_COLOR_NAMES = {
            "Белый",
            "Чёрный",
            "Красный",
            "Синий",
            "Зелёный",
            "Золотой",
            "Фиолетовый",
            "Бирюзовый"
    };

    public static final String[] PIECE_COLOR_FEMININE = {
            "белая",
            "чёрная",
            "красная",
            "синяя",
            "зелёная",
            "золотая",
            "фиолетовая",
            "бирюзовая"
    };

    public static final String[] PIECE_COLOR_PLURAL = {
            "Белые",
            "Чёрные",
            "Красные",
            "Синие",
            "Зелёные",
            "Золотые",
            "Фиолетовые",
            "Бирюзовые"
    };

    public static final String[] PIECE_COLOR_GENITIVE = {
            "белых",
            "чёрных",
            "красных",
            "синих",
            "зелёных",
            "золотых",
            "фиолетовых",
            "бирюзовых"
    };

    private static final int[][] PIECE_PALETTES = {
            // 0: Белый
            {0xFFFFFFFF, 0xFFD7CCC8, 0xFFB0A090, 0xFFC5B8AA, 0xFFFFCA28, 0xFFB28704},
            // 1: Чёрный
            {0xFF4A4A4A, 0xFF141414, 0xFF707070, 0xFF3E3E3E, 0xFFFFCA28, 0xFFB28704},
            // 2: Красный
            {0xFFFF5252, 0xFF9A0007, 0xFFFF8A80, 0xFFC62828, 0xFFFFD54F, 0xFF7F0000},
            // 3: Синий
            {0xFF42A5F5, 0xFF0D47A1, 0xFF90CAF9, 0xFF1976D2, 0xFFFFD54F, 0xFF002171},
            // 4: Зелёный
            {0xFF66BB6A, 0xFF1B5E20, 0xFFA5D6A7, 0xFF2E7D32, 0xFFFFD54F, 0xFF003300},
            // 5: Золотой
            {0xFFFFE082, 0xFFC68400, 0xFFFFF8E1, 0xFFFFB300, 0xFFD32F2F, 0xFF7F0000},
            // 6: Фиолетовый
            {0xFFBA68C8, 0xFF4A148C, 0xFFE1BEE7, 0xFF7B1FA2, 0xFFFFD54F, 0xFF311B92},
            // 7: Бирюзовый
            {0xFF4DD0E1, 0xFF006064, 0xFFB2EBF2, 0xFF00838F, 0xFFFFD54F, 0xFF00363A}
    };

    private final int row;
    private final int col;
    private final boolean isDark;

    private int piece = CheckersEngine.EMPTY;
    private boolean isSelected = false;
    private boolean isTargetMove = false;
    private boolean isTargetCapture = false;
    private boolean isMandatoryPiece = false;
    private boolean isLastMoveSquare = false;
    private boolean isHintSource = false;
    private boolean isHintTarget = false;
    private boolean showCoords = true;
    private int theme = THEME_WOOD;
    private int whiteSideStyle = 0; // Белый по умолчанию
    private int blackSideStyle = 1; // Чёрный по умолчанию

    private String rankLabel = null;
    private String fileLabel = null;

    private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint piecePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint highlightPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint crownPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint shadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path crownPath = new Path();

    public BoardCellView(Context context, int row, int col) {
        super(context);
        this.row = row;
        this.col = col;
        this.isDark = CheckersEngine.isDarkSquare(row, col);

        setFocusable(true);
        setClickable(true);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);

        ringPaint.setStyle(Paint.Style.STROKE);
        crownPaint.setStyle(Paint.Style.FILL);
        shadowPaint.setColor(0x55000000);
        textPaint.setFakeBoldText(true);
    }

    public void setLabels(String rankLabel, String fileLabel) {
        this.rankLabel = rankLabel;
        this.fileLabel = fileLabel;
        invalidate();
    }

    public void setTheme(int theme) {
        this.theme = theme;
        invalidate();
    }

    public void setPieceStyles(int whiteSideStyle, int blackSideStyle) {
        this.whiteSideStyle = clampStyle(whiteSideStyle);
        this.blackSideStyle = clampStyle(blackSideStyle);
        updateContentDescription();
        invalidate();
    }

    public static int clampStyle(int style) {
        if (style < 0 || style >= PIECE_PALETTES.length) return 0;
        return style;
    }

    public void setShowCoords(boolean showCoords) {
        this.showCoords = showCoords;
        invalidate();
    }

    public void updateState(
            int piece,
            boolean isSelected,
            boolean isTargetMove,
            boolean isTargetCapture,
            boolean isMandatoryPiece,
            boolean isLastMoveSquare,
            boolean isHintSource,
            boolean isHintTarget) {
        this.piece = piece;
        this.isSelected = isSelected;
        this.isTargetMove = isTargetMove;
        this.isTargetCapture = isTargetCapture;
        this.isMandatoryPiece = isMandatoryPiece;
        this.isLastMoveSquare = isLastMoveSquare;
        this.isHintSource = isHintSource;
        this.isHintTarget = isHintTarget;

        updateContentDescription();
        invalidate();
    }

    private void updateContentDescription() {
        String coord = new CheckersEngine.Pos(row, col).toSpokenCoord();
        StringBuilder sb = new StringBuilder();
        sb.append(coord).append(": ");

        if (piece == CheckersEngine.WHITE_MAN) {
            sb.append(PIECE_COLOR_FEMININE[whiteSideStyle]).append(" шашка");
        } else if (piece == CheckersEngine.WHITE_KING) {
            sb.append(PIECE_COLOR_FEMININE[whiteSideStyle]).append(" дамка");
        } else if (piece == CheckersEngine.BLACK_MAN) {
            sb.append(PIECE_COLOR_FEMININE[blackSideStyle]).append(" шашка");
        } else if (piece == CheckersEngine.BLACK_KING) {
            sb.append(PIECE_COLOR_FEMININE[blackSideStyle]).append(" дамка");
        } else {
            sb.append(isDark ? "пустая тёмная клетка" : "светлая клетка");
        }

        if (isSelected) {
            sb.append(", выбрана");
        }
        if (isMandatoryPiece) {
            sb.append(", обязательное взятие");
        }
        if (isTargetCapture) {
            sb.append(", доступно взятие");
        } else if (isTargetMove) {
            sb.append(", доступный ход");
        }
        if (isHintSource) {
            sb.append(", подсказка: выберите эту фигуру");
        } else if (isHintTarget) {
            sb.append(", подсказка: ходите сюда");
        }

        setContentDescription(sb.toString());
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int size = MeasureSpec.getSize(widthMeasureSpec);
        setMeasuredDimension(size, size);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (w == 0 || h == 0) return;

        bgPaint.setColor(getSquareColor());
        canvas.drawRect(0, 0, w, h, bgPaint);

        if (isLastMoveSquare) {
            highlightPaint.setStyle(Paint.Style.FILL);
            highlightPaint.setColor(0x44FFD54F);
            canvas.drawRect(0, 0, w, h, highlightPaint);
        }

        if (isSelected) {
            highlightPaint.setStyle(Paint.Style.FILL);
            highlightPaint.setColor(0x664CAF50);
            canvas.drawRect(0, 0, w, h, highlightPaint);
        }

        if (isHintSource || isHintTarget) {
            highlightPaint.setStyle(Paint.Style.STROKE);
            highlightPaint.setStrokeWidth(w * 0.08f);
            highlightPaint.setColor(0xFF00E5FF);
            float pad = w * 0.05f;
            canvas.drawRect(pad, pad, w - pad, h - pad, highlightPaint);
        }

        if (isMandatoryPiece && !isSelected) {
            highlightPaint.setStyle(Paint.Style.STROKE);
            highlightPaint.setStrokeWidth(w * 0.07f);
            highlightPaint.setColor(0xFFFF7043);
            float pad = w * 0.05f;
            canvas.drawRect(pad, pad, w - pad, h - pad, highlightPaint);
        }

        if (showCoords && (rankLabel != null || fileLabel != null)) {
            textPaint.setTextSize(w * 0.22f);
            textPaint.setColor(isDark ? 0xCCF5E6D3 : 0xCC5D4037);
            if (rankLabel != null) {
                canvas.drawText(rankLabel, w * 0.07f, h * 0.24f, textPaint);
            }
            if (fileLabel != null) {
                float tw = textPaint.measureText(fileLabel);
                canvas.drawText(fileLabel, w - tw - w * 0.07f, h - h * 0.08f, textPaint);
            }
        }

        if (isTargetMove || isTargetCapture) {
            float cx = w / 2f;
            float cy = h / 2f;
            highlightPaint.setStyle(Paint.Style.FILL);
            highlightPaint.setColor(isTargetCapture ? 0xCCFF5252 : 0xBB66BB6A);
            canvas.drawCircle(cx, cy, w * (isTargetCapture ? 0.22f : 0.17f), highlightPaint);

            ringPaint.setStrokeWidth(w * 0.05f);
            ringPaint.setColor(isTargetCapture ? 0xFFFFFFFF : 0xFFE8F5E9);
            canvas.drawCircle(cx, cy, w * (isTargetCapture ? 0.22f : 0.17f), ringPaint);
        }

        if (piece != CheckersEngine.EMPTY) {
            drawPiece(canvas, w, h);
        }
    }

    private int getSquareColor() {
        if (theme == THEME_EMERALD) {
            return isDark ? 0xFF2E6B4F : 0xFFE6EFE9;
        } else if (theme == THEME_CLASSIC) {
            return isDark ? 0xFF455A64 : 0xFFCFD8DC;
        } else {
            return isDark ? 0xFF7B4B2A : 0xFFF0D9B5;
        }
    }

    private void drawPiece(Canvas canvas, int w, int h) {
        float cx = w / 2f;
        float cy = h / 2f;
        float radius = w * 0.39f;

        canvas.drawCircle(cx + w * 0.03f, cy + h * 0.05f, radius, shadowPaint);

        int styleIdx = (piece > 0) ? whiteSideStyle : blackSideStyle;
        int[] pal = PIECE_PALETTES[styleIdx];
        boolean isKing = CheckersEngine.isKing(piece);

        RadialGradient grad = new RadialGradient(
                cx - radius * 0.25f,
                cy - radius * 0.25f,
                radius * 1.25f,
                pal[0],
                pal[1],
                Shader.TileMode.CLAMP);
        piecePaint.setShader(grad);
        canvas.drawCircle(cx, cy, radius, piecePaint);
        piecePaint.setShader(null);

        ringPaint.setStrokeWidth(w * 0.035f);
        ringPaint.setColor(pal[2]);
        canvas.drawCircle(cx, cy, radius * 0.96f, ringPaint);

        ringPaint.setStrokeWidth(w * 0.028f);
        ringPaint.setColor(pal[3]);
        canvas.drawCircle(cx, cy, radius * 0.68f, ringPaint);

        if (isKing) {
            crownPaint.setColor(pal[4]);
            float cw = radius * 0.95f;
            float ch = radius * 0.65f;
            float left = cx - cw / 2f;
            float right = cx + cw / 2f;
            float bottom = cy + ch * 0.45f;
            float top = cy - ch * 0.55f;

            crownPath.reset();
            crownPath.moveTo(left, bottom);
            crownPath.lineTo(left + cw * 0.08f, top + ch * 0.15f);
            crownPath.lineTo(left + cw * 0.32f, cy + ch * 0.05f);
            crownPath.lineTo(cx, top);
            crownPath.lineTo(right - cw * 0.32f, cy + ch * 0.05f);
            crownPath.lineTo(right - cw * 0.08f, top + ch * 0.15f);
            crownPath.lineTo(right, bottom);
            crownPath.close();

            canvas.drawPath(crownPath, crownPaint);

            ringPaint.setStrokeWidth(w * 0.022f);
            ringPaint.setColor(pal[5]);
            canvas.drawPath(crownPath, ringPaint);
        }

        if (isSelected) {
            ringPaint.setStrokeWidth(w * 0.06f);
            ringPaint.setColor(Color.parseColor("#76FF03"));
            canvas.drawCircle(cx, cy, radius * 1.02f, ringPaint);
        }
    }
}
