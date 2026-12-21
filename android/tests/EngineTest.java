import de.sonnerstudio.formulaexmachina.Engine;

import java.util.HashMap;
import java.util.Map;

/** Rechen-Tests fuer die Engine (JVM, ohne Android). */
public class EngineTest {
    private static int passed = 0, failed = 0;

    private static void check(String name, double actual, double expected, double tol) {
        if (Math.abs(actual - expected) <= tol) {
            passed++;
            System.out.println("OK   " + name + " = " + actual);
        } else {
            failed++;
            System.out.println("FAIL " + name + " = " + actual + ", erwartet " + expected);
        }
    }

    private static double solve(String equation, String target, Object... kv) throws Exception {
        Map<String, Double> values = new HashMap<>();
        for (int i = 0; i < kv.length; i += 2)
            values.put((String) kv[i], ((Number) kv[i + 1]).doubleValue());
        Engine.Equation eq = Engine.parseEquation(equation);
        Engine.Isolation iso = Engine.isolate(target, eq);
        if (iso.numeric) return Engine.solveNumeric(target, eq, values);
        return iso.expression.eval(values);
    }

    public static void main(String[] args) throws Exception {
        // Klassiker aus dem Katalog
        check("Newton m=F/a", solve("F = m * a", "m", "F", 100, "a", 5), 20, 1e-9);
        check("Newton a=F/m", solve("F = m * a", "a", "F", 100, "m", 20), 5, 1e-9);
        check("Ekin v", solve("E = 0.5 * m * v^2", "v", "E", 1000, "m", 20), 10, 1e-9);
        check("Gas T", solve("p = (n * 8.314462618 * T) / V", "T",
                "p", 101325, "n", 1, "V", 0.024), 292.6, 0.5);
        check("Planck E (wiss. Schreibweise)", solve("E = 6.62607015e-34 * f", "E", "f", 5e14),
                3.313e-19, 1e-21);
        check("Gravitation r", solve("F = 6.67430e-11 * (m1 * m2) / r^2", "r",
                "F", 1, "m1", 1e12, "m2", 1e12), Math.sqrt(6.6743e13), 1);
        check("Goldener Schnitt", solve("Phi = (1 + sqrt(5)) / 2", "Phi"), 1.6180339887, 1e-9);
        check("Fibonacci Binet n=10",
                solve("Fn = (1.6180339887^n - (-0.6180339887)^n) / 2.2360679775", "Fn", "n", 10),
                55, 0.01);
        check("Shannon SNR (ln-Umkehrung)",
                solve("C = B * (ln(1 + SNR) / 0.69314718056)", "SNR", "C", 10, "B", 1),
                1023, 1);
        // Numerisch: Variable kommt mehrfach vor
        check("Weg-Zeit t numerisch", solve("s = v0 * t + 0.5 * a * t^2", "t",
                "s", 100, "v0", 10, "a", 2), 6.18034, 1e-4);
        check("Zinseszins n numerisch", solve("Kn = K0 * (1 + p / 100)^n", "n",
                "Kn", 2000, "K0", 1000, "p", 5), 14.2067, 1e-3);
        check("Annuitaet i numerisch",
                solve("A = S0 * ((1 + i)^n * i) / ((1 + i)^n - 1)", "i",
                        "A", 1200, "S0", 10000, "n", 10), 0.03463, 1e-4);

        // Eiformen (Huehnerei 57 x 44 mm)
        check("Ei Formindex", solve("I = 100 * B / L", "I", "B", 44, "L", 57), 77.193, 0.01);
        check("Ei Volumen Ellipsoid cm3",
                solve("V = 3.1415926536 * L * B^2 / 6", "V", "L", 57, "B", 44) / 1000, 57.78, 0.05);
        check("Ei Volumen Narushin cm3",
                solve("V = (0.6057 - 0.0018 * B) * L * B^2", "V", "L", 57, "B", 44) / 1000, 58.10, 0.05);
        check("Ei Oberflaeche Narushin cm2",
                solve("S = (3.155 - 0.0136 * L + 0.0115 * B) * L * B", "S", "L", 57, "B", 44) / 100,
                72.38, 0.05);
        check("Ei Exzentrizitaet", solve("e = sqrt(1 - B^2 / L^2)", "e", "B", 44, "L", 57),
                0.6357, 0.001);
        check("Ei Oberflaeche Sphaeroid cm2",
                solve("S = 2 * 3.1415926536 * b^2 + 2 * 3.1415926536 * a * b * asin(e) / e", "S",
                        "a", 28.5, "b", 22, "e", 0.6357) / 100, 73.10, 0.1);
        check("Ei Profil y bei x=10",
                solve("y = (B / 2) * sqrt((L^2 - 4 * x^2) / (L^2 + 8 * w * x + 4 * w^2))", "y",
                        "B", 44, "L", 57, "w", 3, "x", 10), 19.78, 0.05);
        check("Ei Profil breiteste Stelle y=B/2 bei x=-w",
                solve("y = (B / 2) * sqrt((L^2 - 4 * x^2) / (L^2 + 8 * w * x + 4 * w^2))", "y",
                        "B", 44, "L", 57, "w", 3, "x", -3), 22.0, 0.01);
        check("Ei Masse", solve("m = rho * V", "m", "rho", 1.05, "V", 58), 60.9, 0.01);

        // Wirbeltrichter (vmax = 2 m/s, rc = 5 cm)
        check("Wirbel Gamma", solve("Gamma = 2 * 3.1415926536 * r * v", "Gamma", "r", 0.05, "v", 2),
                0.6283, 0.001);
        check("Wirbel v aussen", solve("v = Gamma / (2 * 3.1415926536 * r)", "v",
                "Gamma", 0.6283, "r", 0.1), 1.0, 0.01);
        check("Wirbel v Kern", solve("v = vmax * r / rc", "v", "vmax", 2, "r", 0.025, "rc", 0.05),
                1.0, 1e-9);
        check("Wirbel vmax", solve("vmax = Gamma / (2 * 3.1415926536 * rc)", "vmax",
                "Gamma", 0.6283, "rc", 0.05), 2.0, 0.01);
        check("Wirbel Profil h bei r=10cm",
                solve("h = Gamma^2 / (8 * 3.1415926536^2 * g * r^2)", "h",
                        "Gamma", 0.6283, "g", 9.81, "r", 0.1), 0.0510, 0.001);
        check("Wirbel Trichtertiefe", solve("H = vmax^2 / g", "H", "vmax", 2, "g", 9.81),
                0.4077, 0.001);
        check("Wirbel Druckabfall", solve("dp = rho * vmax^2", "dp", "rho", 1000, "vmax", 2),
                4000, 1e-9);
        check("Torricelli", solve("v = sqrt(2 * g * h)", "v", "g", 9.81, "h", 0.2), 1.9809, 0.001);
        check("Volumenstrom", solve("Q = A * v", "Q", "A", 0.001, "v", 2), 0.002, 1e-12);
        check("Trichtervolumen", solve("V = 3.1415926536 * R^2 * H / 3", "V", "R", 0.1, "H", 0.41),
                0.004293, 0.00001);

        // Weitere Zielvariablen mit realistischen Werten
        check("Pythagoras a", solve("c = sqrt(a^2 + b^2)", "a", "c", 5, "b", 4), 3, 1e-9);
        check("Michaelis-Menten S", solve("v = (Vmax * S) / (Km + S)", "S",
                "v", 5, "Vmax", 10, "Km", 2), 2, 1e-6);
        check("Fick D", solve("J = D * (c1 - c2) / d", "D", "J", 10, "c1", 20, "c2", 10, "d", 1),
                1, 1e-9);
        check("Amdahl p", solve("S = 1 / ((1 - p) + (p / s))", "p", "S", 1.5, "s", 4),
                0.44444, 1e-4);
        check("Annuitaet n", solve("A = S0 * ((1 + i)^n * i) / ((1 + i)^n - 1)", "n",
                "A", 1200, "S0", 10000, "i", 0.0346), 10, 0.01);
        check("Ei Profil L numerisch",
                solve("y = (B / 2) * sqrt((L^2 - 4 * x^2) / (L^2 + 8 * w * x + 4 * w^2))", "L",
                        "y", 19.7783, "B", 44, "w", 3, "x", 10), 57, 0.1);
        check("Ei Profil x numerisch",
                solve("y = (B / 2) * sqrt((L^2 - 4 * x^2) / (L^2 + 8 * w * x + 4 * w^2))", "x",
                        "y", 19.7783, "B", 44, "L", 57, "w", 3), 10, 0.1);
        check("Ei Sphaeroid e numerisch",
                solve("S = 2 * 3.1415926536 * b^2 + 2 * 3.1415926536 * a * b * asin(e) / e", "e",
                        "S", 7310, "a", 28.5, "b", 22), 0.6357, 0.01);

        System.out.println("\n" + passed + " bestanden, " + failed + " fehlgeschlagen");
        if (failed > 0) System.exit(1);
    }
}
