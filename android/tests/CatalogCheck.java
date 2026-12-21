import de.sonnerstudio.formulaexmachina.Engine;

import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Prueft jede Formel des Katalogs: Gleichung parsen, nach jeder Variablen
 * umstellen und mit Beispiel-/Standardwerten auswerten.
 */
public class CatalogCheck {
    public static void main(String[] args) throws Exception {
        String json = new String(Files.readAllBytes(Paths.get(args[0])), "UTF-8");
        // Formeln grob zerlegen
        String[] chunks = json.split("\"id\":\"");
        int formulas = 0, targets = 0, ok = 0, numeric = 0;
        List<String> problems = new ArrayList<>();
        Pattern eqPattern = Pattern.compile("\"rawEquation\":\"([^\"]*)\"");
        Pattern symPattern = Pattern.compile("\"symbol\":\"([^\"]*)\"");
        for (int i = 1; i < chunks.length; i++) {
            String chunk = chunks[i];
            String id = chunk.substring(0, chunk.indexOf('"'));
            if (id.length() < 3 || !chunk.contains("rawEquation")) continue;
            Matcher em = eqPattern.matcher(chunk);
            if (!em.find()) continue;
            String equation = em.group(1);
            // Variablen nur bis zum naechsten Formel-Eintrag (Chunk-Ende ok, da getrennt)
            List<String> symbols = new ArrayList<>();
            Matcher sm = symPattern.matcher(chunk);
            while (sm.find()) {
                if (!symbols.contains(sm.group(1))) symbols.add(sm.group(1));
            }
            formulas++;
            Engine.Equation eq;
            try {
                eq = Engine.parseEquation(equation);
            } catch (Exception e) {
                problems.add(id + ": Parsefehler " + e.getMessage());
                continue;
            }
            for (String target : symbols) {
                targets++;
                Map<String, Double> values = new HashMap<>();
                for (String s : symbols) {
                    if (s.equals(target)) continue;
                    values.put(s, defaultFor(s));
                }
                try {
                    Engine.Isolation iso = Engine.isolate(target, eq);
                    double result = iso.numeric
                            ? Engine.solveNumeric(target, eq, values)
                            : iso.expression.eval(values);
                    if (iso.numeric) numeric++;
                    if (Double.isNaN(result) || Double.isInfinite(result)) {
                        problems.add(id + " -> " + target + ": Ergebnis nicht endlich");
                    } else {
                        ok++;
                    }
                } catch (Exception e) {
                    problems.add(id + " -> " + target + ": " + e.getMessage());
                }
            }
        }
        System.out.println("Formeln: " + formulas + ", Zielvariablen geprueft: " + targets
                + ", ok: " + ok + ", davon numerisch: " + numeric);
        for (String p : problems) System.out.println("PROBLEM " + p);
    }

    private static double defaultFor(String symbol) {
        switch (symbol) {
            case "g": return 9.81;
            case "T": case "TH": return 400;
            case "TK": return 300;
            case "rho": return 1000;
            case "L": return 57;
            case "B": return 44;
            case "w": return 3;
            case "x": return 10;
            case "a": return 28.5;
            case "b": return 22;
            case "e": return 0.6357;
            case "Gamma": return 0.6283;
            case "rc": return 0.05;
            case "r": return 0.1;
            case "R": return 0.1;
            case "vmax": return 2;
            case "h": return 0.2;
            case "H": return 0.41;
            case "A": return 0.001;
            case "V": return 58;
            case "p": return 5;
            case "q": return 0.5;
            case "eta": return 0.5;
            case "mu": return 0.3;
            case "cw": return 0.4;
            case "eps": return 0.01;
            case "SNR": return 100;
            case "s": return 2;
            case "i": return 0.05;
            case "n": return 10;
            default: return 10;
        }
    }
}
