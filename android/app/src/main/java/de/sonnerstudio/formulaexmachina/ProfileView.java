package de.sonnerstudio.formulaexmachina;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;

/**
 * Zeichnet die Eikontur (Huegelschaeffer-Profil) bzw. das Wirbeltrichter-
 * Profil (Rankine) zur gewaehlten Formel – live aus den Eingabewerten.
 */
public class ProfileView extends View {
    public static final int MODE_EGG = 1;
    public static final int MODE_VORTEX = 2;

    private int mode = MODE_EGG;
    private double p1 = 57, p2 = 44, p3 = 3;      // Ei: L, B, w
    private double gamma = 0.6283, rc = 0.05;      // Wirbel
    private boolean dark = true;

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint axis = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint water = new Paint(Paint.ANTI_ALIAS_FLAG);

    public ProfileView(Context context) {
        super(context);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(4f);
        axis.setStrokeWidth(2f);
    }

    public void showEgg(double length, double breadth, double w, boolean dark) {
        mode = MODE_EGG;
        p1 = length > 0 ? length : 57;
        p2 = breadth > 0 ? breadth : 44;
        p3 = w;
        this.dark = dark;
        invalidate();
    }

    public void showVortex(double gamma, double coreRadius, boolean dark) {
        mode = MODE_VORTEX;
        this.gamma = gamma > 0 ? gamma : 0.6283;
        this.rc = coreRadius > 0 ? coreRadius : 0.05;
        this.dark = dark;
        invalidate();
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int w = MeasureSpec.getSize(widthSpec);
        setMeasuredDimension(w, (int) (w * 0.52f));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int gold = Color.rgb(255, 215, 0);
        int blue = Color.rgb(10, 132, 255);
        axis.setColor(dark ? Color.argb(90, 255, 255, 255) : Color.argb(90, 0, 0, 0));
        if (mode == MODE_EGG) drawEgg(canvas, gold, blue);
        else drawVortex(canvas, gold, blue);
    }

    private void drawEgg(Canvas canvas, int gold, int blue) {
        float w = getWidth(), h = getHeight();
        float pad = h * 0.10f;
        double L = p1, B = p2, shift = Math.max(-L / 4, Math.min(L / 4, p3));
        double scale = Math.min((w - 2 * pad) / L, (h - 2 * pad) / B);
        float cx = w / 2f, cy = h / 2f;
        // Achsen
        canvas.drawLine(pad / 2, cy, w - pad / 2, cy, axis);
        canvas.drawLine(cx, pad / 2, cx, h - pad / 2, axis);
        Path path = new Path();
        int steps = 140;
        for (int i = 0; i <= steps; i++) {
            double x = -L / 2 + L * i / steps;
            double y = eggY(x, L, B, shift);
            float px = (float) (cx + x * scale);
            float py = (float) (cy - y * scale);
            if (i == 0) path.moveTo(px, py); else path.lineTo(px, py);
        }
        for (int i = steps; i >= 0; i--) {
            double x = -L / 2 + L * i / steps;
            double y = eggY(x, L, B, shift);
            path.lineTo((float) (cx + x * scale), (float) (cy + y * scale));
        }
        path.close();
        fill.setColor(Color.argb(dark ? 46 : 36, 255, 215, 0));
        fill.setStyle(Paint.Style.FILL);
        canvas.drawPath(path, fill);
        stroke.setColor(gold);
        canvas.drawPath(path, stroke);
        // breiteste Stelle markieren
        double xm = -shift;
        double ym = eggY(xm, L, B, shift);
        fill.setColor(blue);
        canvas.drawCircle((float) (cx + xm * scale), (float) (cy - ym * scale), 7f, fill);
        canvas.drawCircle((float) (cx + xm * scale), (float) (cy + ym * scale), 7f, fill);
    }

    private static double eggY(double x, double L, double B, double w) {
        double num = L * L - 4 * x * x;
        double den = L * L + 8 * w * x + 4 * w * w;
        if (num <= 0 || den <= 0) return 0;
        return (B / 2) * Math.sqrt(num / den);
    }

    private void drawVortex(Canvas canvas, int gold, int blue) {
        float w = getWidth(), h = getHeight();
        float padX = w * 0.06f, top = h * 0.16f, bottom = h * 0.92f;
        double g = 9.81;
        double vmax = gamma / (2 * Math.PI * rc);
        double depth = vmax * vmax / g;
        double rMax = rc * 6;
        // Oberflaechenhoehe z(r): 0 = fernes Niveau, negativ = Absenkung
        java.util.function.DoubleFunction<Double> z = r -> {
            double ar = Math.abs(r);
            if (ar >= rc) return -gamma * gamma / (8 * Math.PI * Math.PI * g * ar * ar);
            double atCore = depth / 2;
            double inside = (vmax * vmax / (2 * g)) * (1 - (ar * ar) / (rc * rc));
            return -(atCore + inside);
        };
        double zMin = -depth;
        float cx = w / 2f;
        // fernes Niveau
        canvas.drawLine(padX, top, w - padX, top, axis);
        canvas.drawLine(cx, top - h * 0.08f, cx, bottom, axis);
        Path surface = new Path();
        Path body = new Path();
        int steps = 160;
        for (int i = 0; i <= steps; i++) {
            double r = -rMax + 2 * rMax * i / steps;
            float px = (float) (cx + r / rMax * (w / 2 - padX));
            float py = (float) (top + (0 - z.apply(r)) / Math.max(1e-9, -zMin) * (bottom - top) * 0.92f);
            if (i == 0) { surface.moveTo(px, py); body.moveTo(px, py); }
            else { surface.lineTo(px, py); body.lineTo(px, py); }
        }
        body.lineTo(w - padX, bottom);
        body.lineTo(padX, bottom);
        body.close();
        water.setStyle(Paint.Style.FILL);
        water.setColor(Color.argb(dark ? 70 : 55, 10, 132, 255));
        canvas.drawPath(body, water);
        stroke.setColor(blue);
        canvas.drawPath(surface, stroke);
        // Kernrand markieren
        fill.setColor(gold);
        for (int s = -1; s <= 1; s += 2) {
            float px = (float) (cx + s * rc / rMax * (w / 2 - padX));
            float py = (float) (top + (depth / 2) / Math.max(1e-9, depth) * (bottom - top) * 0.92f);
            canvas.drawCircle(px, py, 7f, fill);
        }
    }
}
