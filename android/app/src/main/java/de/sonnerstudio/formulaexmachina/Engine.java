package de.sonnerstudio.formulaexmachina;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Mathematische Engine von Formula ex Machina, portiert aus der Swift-Engine
 * (FormulaEngine) des macOS-Originals und erweitert um:
 *  - wissenschaftliche Schreibweise (6.626e-34)
 *  - Umkehrfunktionen (asin, acos, atan) beim symbolischen Umstellen
 *  - numerisches Loesen, wenn eine Variable mehrfach vorkommt
 */
public final class Engine {
    private Engine() {}

    public static class MathException extends Exception {
        public MathException(String message) { super(message); }
    }

    // ---------------------------------------------------------------- Knoten
    public abstract static class Node {
        public abstract double eval(Map<String, Double> values) throws MathException;
        public abstract void collectSymbols(Set<String> out);
        public abstract String pretty(int parentPrecedence);
        public abstract Node simplify();

        public boolean contains(String symbol) {
            Set<String> s = new HashSet<>();
            collectSymbols(s);
            return s.contains(symbol);
        }
        public Set<String> symbols() {
            Set<String> s = new HashSet<>();
            collectSymbols(s);
            return s;
        }
        public String pretty() { return pretty(0); }
        @Override public String toString() { return pretty(0); }
    }

    public static final class Num extends Node {
        public final double value;
        public Num(double value) { this.value = value; }
        public double eval(Map<String, Double> v) { return value; }
        public void collectSymbols(Set<String> out) {}
        public Node simplify() { return this; }
        public String pretty(int p) { return formatNumber(value); }
    }

    public static final class Sym extends Node {
        public final String name;
        public Sym(String name) { this.name = name; }
        public double eval(Map<String, Double> values) throws MathException {
            Double v = values.get(name);
            if (v == null) throw new MathException("Die Variable '" + name + "' ist nicht belegt.");
            return v;
        }
        public void collectSymbols(Set<String> out) { out.add(name); }
        public Node simplify() { return this; }
        public String pretty(int p) { return displaySymbol(name); }
    }

    public static final class Bin extends Node {
        public final char op; // + - * /
        public final Node left, right;
        public Bin(char op, Node left, Node right) { this.op = op; this.left = left; this.right = right; }
        public double eval(Map<String, Double> values) throws MathException {
            double l = left.eval(values), r = right.eval(values);
            switch (op) {
                case '+': return l + r;
                case '-': return l - r;
                case '*': return l * r;
                case '/':
                    if (Math.abs(r) < 1e-300) throw new MathException("Division durch Null ist nicht definiert.");
                    return l / r;
                default: throw new MathException("Unbekannter Operator " + op);
            }
        }
        public void collectSymbols(Set<String> out) { left.collectSymbols(out); right.collectSymbols(out); }
        public Node simplify() {
            Node l = left.simplify(), r = right.simplify();
            if (l instanceof Num && r instanceof Num) {
                try { return new Num(new Bin(op, l, r).eval(java.util.Collections.emptyMap())); }
                catch (MathException ignored) { return new Bin(op, l, r); }
            }
            switch (op) {
                case '+':
                    if (isZero(l)) return r;
                    if (isZero(r)) return l;
                    break;
                case '-':
                    if (isZero(r)) return l;
                    if (isZero(l)) return new Neg(r).simplify();
                    break;
                case '*':
                    if (isZero(l) || isZero(r)) return new Num(0);
                    if (isOne(l)) return r;
                    if (isOne(r)) return l;
                    if (isMinusOne(l)) return new Neg(r).simplify();
                    if (isMinusOne(r)) return new Neg(l).simplify();
                    break;
                case '/':
                    if (isZero(l)) return new Num(0);
                    if (isOne(r)) return l;
                    break;
            }
            return new Bin(op, l, r);
        }
        public String pretty(int parent) {
            int prec = (op == '+' || op == '-') ? 1 : 2;
            String ls = left.pretty(prec);
            String rs = right.pretty(op == '-' || op == '/' ? prec + 1 : prec);
            String symbol = op == '*' ? "·" : op == '/' ? "/" : String.valueOf(op);
            String s = ls + " " + symbol + " " + rs;
            return prec < parent ? "(" + s + ")" : s;
        }
    }

    public static final class Neg extends Node {
        public final Node child;
        public Neg(Node child) { this.child = child; }
        public double eval(Map<String, Double> v) throws MathException { return -child.eval(v); }
        public void collectSymbols(Set<String> out) { child.collectSymbols(out); }
        public Node simplify() {
            Node c = child.simplify();
            if (c instanceof Num) return new Num(-((Num) c).value);
            if (c instanceof Neg) return ((Neg) c).child;
            return new Neg(c);
        }
        public String pretty(int parent) {
            String s = "−" + child.pretty(3);
            return parent > 2 ? "(" + s + ")" : s;
        }
    }

    public static final class Pow extends Node {
        public final Node base, exponent;
        public Pow(Node base, Node exponent) { this.base = base; this.exponent = exponent; }
        public double eval(Map<String, Double> values) throws MathException {
            double b = base.eval(values), e = exponent.eval(values);
            double r = Math.pow(b, e);
            if (Double.isNaN(r)) throw new MathException("Ungültige Potenzberechnung (" + b + "^" + e + ").");
            return r;
        }
        public void collectSymbols(Set<String> out) { base.collectSymbols(out); exponent.collectSymbols(out); }
        public Node simplify() {
            Node b = base.simplify(), e = exponent.simplify();
            if (e instanceof Num) {
                double ev = ((Num) e).value;
                if (ev == 0) return new Num(1);
                if (ev == 1) return b;
                if (b instanceof Num) {
                    double r = Math.pow(((Num) b).value, ev);
                    if (!Double.isNaN(r) && !Double.isInfinite(r)) return new Num(r);
                }
            }
            if (b instanceof Num && ((Num) b).value == 1) return new Num(1);
            return new Pow(b, e);
        }
        public String pretty(int parent) {
            String s;
            if (exponent instanceof Num) {
                double e = ((Num) exponent).value;
                if (e == 2) s = base.pretty(4) + "²";
                else if (e == 3) s = base.pretty(4) + "³";
                else if (e == 0.5) s = "√(" + base.pretty(0) + ")";
                else s = base.pretty(4) + "^" + exponent.pretty(4);
            } else {
                s = base.pretty(4) + "^(" + exponent.pretty(0) + ")";
            }
            return parent > 3 ? "(" + s + ")" : s;
        }
    }

    public static final class Func extends Node {
        public final String name;
        public final Node arg;
        public Func(String name, Node arg) { this.name = name; this.arg = arg; }
        public double eval(Map<String, Double> values) throws MathException {
            double a = arg.eval(values);
            switch (name) {
                case "sqrt":
                    if (a < 0) throw new MathException("Wurzel aus einer negativen Zahl kann im Reellen nicht gezogen werden.");
                    return Math.sqrt(a);
                case "sin": return Math.sin(a);
                case "cos": return Math.cos(a);
                case "tan": return Math.tan(a);
                case "asin":
                    if (a < -1 || a > 1) throw new MathException("asin(x) erfordert −1 ≤ x ≤ 1.");
                    return Math.asin(a);
                case "acos":
                    if (a < -1 || a > 1) throw new MathException("acos(x) erfordert −1 ≤ x ≤ 1.");
                    return Math.acos(a);
                case "atan": return Math.atan(a);
                case "ln":
                    if (a <= 0) throw new MathException("ln(x) erfordert x > 0.");
                    return Math.log(a);
                case "log10":
                    if (a <= 0) throw new MathException("log10(x) erfordert x > 0.");
                    return Math.log10(a);
                case "exp": return Math.exp(a);
                case "abs": return Math.abs(a);
                default: throw new MathException("Unbekannte Funktion " + name);
            }
        }
        public void collectSymbols(Set<String> out) { arg.collectSymbols(out); }
        public Node simplify() {
            Node a = arg.simplify();
            if (a instanceof Num) {
                try {
                    double r = new Func(name, a).eval(java.util.Collections.emptyMap());
                    if (!Double.isNaN(r) && !Double.isInfinite(r)) return new Num(r);
                } catch (MathException ignored) {}
            }
            return new Func(name, a);
        }
        public String pretty(int parent) {
            if (name.equals("sqrt")) return "√(" + arg.pretty(0) + ")";
            return name + "(" + arg.pretty(0) + ")";
        }
    }

    private static boolean isZero(Node n) { return n instanceof Num && ((Num) n).value == 0; }
    private static boolean isOne(Node n) { return n instanceof Num && ((Num) n).value == 1; }
    private static boolean isMinusOne(Node n) { return n instanceof Num && ((Num) n).value == -1; }

    public static String displaySymbol(String name) {
        switch (name) {
            case "Gamma": return "Γ";
            case "Phi": return "Φ";
            case "rho": return "ρ";
            case "mu": return "μ";
            case "eta": return "η";
            case "lambda": return "λ";
            case "sigma": return "σ";
            case "eps": return "ε";
            case "gamma": return "γ";
            case "dp": return "Δp";
            case "dT": return "ΔT";
            case "dG": return "ΔG";
            case "dH": return "ΔH";
            case "dS": return "ΔS";
            default: return name;
        }
    }

    public static String formatNumber(double v) {
        if (Double.isNaN(v)) return "—";
        if (Double.isInfinite(v)) return v > 0 ? "∞" : "−∞";
        if (v == Math.rint(v) && Math.abs(v) < 1e15) return String.valueOf((long) v);
        double a = Math.abs(v);
        if (a != 0 && (a >= 1e12 || a < 1e-6)) {
            return String.format(java.util.Locale.US, "%.6g", v);
        }
        String s = String.format(java.util.Locale.US, "%.10g", v);
        return s;
    }

    /** Deutsche Anzeige mit Komma. */
    public static String formatDisplay(double v, boolean german) {
        String s = formatNumber(v);
        if (german) s = s.replace('.', ',');
        return s;
    }

    // ---------------------------------------------------------------- Parser
    private static final Set<String> FUNCTIONS = new HashSet<>(java.util.Arrays.asList(
            "sqrt", "sin", "cos", "tan", "asin", "acos", "atan", "ln", "log10", "exp", "abs"));

    public static final class Equation {
        public final Node lhs, rhs;
        public Equation(Node lhs, Node rhs) { this.lhs = lhs; this.rhs = rhs; }
        public boolean contains(String s) { return lhs.contains(s) || rhs.contains(s); }
        public String pretty() { return lhs.pretty() + " = " + rhs.pretty(); }
    }

    public static Equation parseEquation(String input) throws MathException {
        int eq = input.indexOf('=');
        if (eq < 0) throw new MathException("Gleichung muss ein Gleichheitszeichen '=' enthalten.");
        Node l = new Parser(input.substring(0, eq)).parse();
        Node r = new Parser(input.substring(eq + 1)).parse();
        return new Equation(l, r);
    }

    public static Node parseExpression(String input) throws MathException {
        return new Parser(input).parse();
    }

    private static final class Parser {
        private final String s;
        private int pos;
        Parser(String s) { this.s = s; }

        Node parse() throws MathException {
            Node n = parseAdditive();
            skipWs();
            if (pos < s.length()) throw new MathException("Syntaxfehler: unerwartetes Zeichen '" + s.charAt(pos) + "'.");
            return n;
        }
        private void skipWs() { while (pos < s.length() && Character.isWhitespace(s.charAt(pos))) pos++; }
        private boolean eat(char c) {
            skipWs();
            if (pos < s.length() && s.charAt(pos) == c) { pos++; return true; }
            return false;
        }
        private Node parseAdditive() throws MathException {
            Node n = parseMultiplicative();
            while (true) {
                if (eat('+')) n = new Bin('+', n, parseMultiplicative());
                else if (eat('-')) n = new Bin('-', n, parseMultiplicative());
                else return n;
            }
        }
        private Node parseMultiplicative() throws MathException {
            Node n = parsePower();
            while (true) {
                skipWs();
                if (pos < s.length() && (s.charAt(pos) == '*' || s.charAt(pos) == '·' || s.charAt(pos) == '×')) {
                    pos++; n = new Bin('*', n, parsePower());
                } else if (eat('/')) {
                    n = new Bin('/', n, parsePower());
                } else return n;
            }
        }
        private Node parsePower() throws MathException {
            Node base = parseUnary();
            if (eat('^')) return new Pow(base, parsePower());
            return base;
        }
        private Node parseUnary() throws MathException {
            if (eat('-')) return new Neg(parseUnary());
            if (eat('+')) return parseUnary();
            return parsePrimary();
        }
        private Node parsePrimary() throws MathException {
            skipWs();
            if (pos >= s.length()) throw new MathException("Syntaxfehler: unerwartetes Ende des Ausdrucks.");
            char c = s.charAt(pos);
            if (c == '(') {
                pos++;
                Node n = parseAdditive();
                if (!eat(')')) throw new MathException("Syntaxfehler: schließende Klammer ')' erwartet.");
                return n;
            }
            if (Character.isDigit(c) || c == '.') {
                int start = pos;
                while (pos < s.length() && (Character.isDigit(s.charAt(pos)) || s.charAt(pos) == '.')) pos++;
                // wissenschaftliche Schreibweise, z. B. 6.626e-34
                if (pos < s.length() && (s.charAt(pos) == 'e' || s.charAt(pos) == 'E')) {
                    int save = pos;
                    pos++;
                    if (pos < s.length() && (s.charAt(pos) == '+' || s.charAt(pos) == '-')) pos++;
                    if (pos < s.length() && Character.isDigit(s.charAt(pos))) {
                        while (pos < s.length() && Character.isDigit(s.charAt(pos))) pos++;
                    } else {
                        pos = save;
                    }
                }
                try {
                    return new Num(Double.parseDouble(s.substring(start, pos)));
                } catch (NumberFormatException e) {
                    throw new MathException("Syntaxfehler: ungültige Zahl '" + s.substring(start, pos) + "'.");
                }
            }
            if (Character.isLetter(c) || c == '_') {
                int start = pos;
                while (pos < s.length()) {
                    char ch = s.charAt(pos);
                    if (Character.isLetterOrDigit(ch) || ch == '_') pos++;
                    else break;
                }
                String id = s.substring(start, pos);
                if (FUNCTIONS.contains(id) && eat('(')) {
                    Node arg = parseAdditive();
                    if (!eat(')')) throw new MathException("Syntaxfehler: ')' für Funktion '" + id + "' fehlt.");
                    return new Func(id, arg);
                }
                if (id.equals("pi")) return new Num(Math.PI);
                return new Sym(id);
            }
            throw new MathException("Syntaxfehler: unerwartetes Zeichen '" + c + "'.");
        }
    }

    // ------------------------------------------------- Symbolisches Umstellen
    public static final class Step {
        public final String explanation;
        public final Equation equation;
        public Step(String explanation, Equation equation) {
            this.explanation = explanation; this.equation = equation;
        }
    }

    public static final class Isolation {
        public final Node expression; // null bei numerischer Loesung
        public final List<Step> steps;
        public final boolean numeric;
        public Isolation(Node expression, List<Step> steps, boolean numeric) {
            this.expression = expression; this.steps = steps; this.numeric = numeric;
        }
    }

    public static Isolation isolate(String target, Equation equation) throws MathException {
        if (!equation.contains(target))
            throw new MathException("Die Variable '" + target + "' kommt in der Gleichung nicht vor.");
        List<Step> steps = new ArrayList<>();
        Equation cur = equation;
        steps.add(new Step("Ausgangsgleichung", cur));

        if (isSymbol(cur.lhs, target) && !cur.rhs.contains(target)) {
            return new Isolation(cur.rhs.simplify(), steps, false);
        }
        if (isSymbol(cur.rhs, target) && !cur.lhs.contains(target)) {
            cur = new Equation(cur.rhs, cur.lhs);
            steps.add(new Step("Seiten der Gleichung vertauschen", cur));
            return new Isolation(cur.rhs.simplify(), steps, false);
        }
        if (!cur.lhs.contains(target) && cur.rhs.contains(target)) {
            cur = new Equation(cur.rhs, cur.lhs);
            steps.add(new Step("Seiten vertauschen, um die Zielvariable nach links zu bringen", cur));
        }
        for (int i = 0; i < 40 && !isSymbol(cur.lhs, target); i++) {
            Object[] next = peel(cur, target);
            if (next == null) break;
            cur = (Equation) next[0];
            steps.add(new Step((String) next[1], cur));
        }
        if (isSymbol(cur.lhs, target) && !cur.rhs.contains(target)) {
            Node expr = cur.rhs.simplify();
            Equation done = new Equation(cur.lhs, expr);
            if (!done.pretty().equals(cur.pretty()))
                steps.add(new Step("Vereinfachen", done));
            return new Isolation(expr, steps, false);
        }
        // Numerischer Weg: Variable kommt mehrfach oder auf beiden Seiten vor.
        steps.add(new Step("Die Variable kommt mehrfach vor – sie wird numerisch "
                + "mit dem Bisektionsverfahren bestimmt", cur));
        return new Isolation(null, steps, true);
    }

    private static boolean isSymbol(Node n, String name) {
        return n instanceof Sym && ((Sym) n).name.equals(name);
    }

    /** Ein Umformungsschritt; gibt {neue Gleichung, Erklaerung} oder null. */
    private static Object[] peel(Equation eq, String target) {
        Node l = eq.lhs, r = eq.rhs;
        if (l instanceof Bin) {
            Bin b = (Bin) l;
            boolean inA = b.left.contains(target), inB = b.right.contains(target);
            if (inA == inB) return null; // beide oder keine Seite
            switch (b.op) {
                case '+':
                    if (inA) return step(new Equation(b.left, new Bin('-', r, b.right)),
                            "Subtraktion von " + b.right.pretty() + " auf beiden Seiten");
                    return step(new Equation(b.right, new Bin('-', r, b.left)),
                            "Subtraktion von " + b.left.pretty() + " auf beiden Seiten");
                case '-':
                    if (inA) return step(new Equation(b.left, new Bin('+', r, b.right)),
                            "Addition von " + b.right.pretty() + " auf beiden Seiten");
                    return step(new Equation(b.right, new Bin('-', b.left, r)),
                            "Umstellen: " + b.right.pretty() + " = " + b.left.pretty() + " − (" + r.pretty() + ")");
                case '*':
                    if (inA) return step(new Equation(b.left, new Bin('/', r, b.right)),
                            "Division durch " + b.right.pretty() + " auf beiden Seiten");
                    return step(new Equation(b.right, new Bin('/', r, b.left)),
                            "Division durch " + b.left.pretty() + " auf beiden Seiten");
                case '/':
                    if (inA) return step(new Equation(b.left, new Bin('*', r, b.right)),
                            "Multiplikation mit " + b.right.pretty() + " auf beiden Seiten");
                    return step(new Equation(b.right, new Bin('/', b.left, r)),
                            "Multiplikation mit " + b.right.pretty() + " und Division durch (" + r.pretty() + ")");
            }
        }
        if (l instanceof Pow) {
            Pow p = (Pow) l;
            boolean inBase = p.base.contains(target), inExp = p.exponent.contains(target);
            if (inBase && !inExp) {
                if (p.exponent instanceof Num) {
                    double n = ((Num) p.exponent).value;
                    if (n == 2) return step(new Equation(p.base, new Func("sqrt", r)),
                            "Beidseitiges Ziehen der Quadratwurzel");
                    if (n != 0) return step(new Equation(p.base, new Pow(r, new Num(1.0 / n))),
                            "Potenzieren mit 1/" + formatNumber(n) + " auf beiden Seiten");
                }
                return step(new Equation(p.base, new Pow(r, new Bin('/', new Num(1), p.exponent))),
                        "Potenzieren mit 1/(" + p.exponent.pretty() + ") auf beiden Seiten");
            }
            if (inExp && !inBase) {
                return step(new Equation(p.exponent,
                                new Bin('/', new Func("ln", r), new Func("ln", p.base))),
                        "Logarithmieren auf beiden Seiten");
            }
            return null;
        }
        if (l instanceof Func) {
            Func f = (Func) l;
            if (!f.arg.contains(target)) return null;
            switch (f.name) {
                case "sqrt": return step(new Equation(f.arg, new Pow(r, new Num(2))),
                        "Beidseitiges Quadrieren");
                case "ln": return step(new Equation(f.arg, new Func("exp", r)),
                        "Beidseitiges Exponenzieren (e^…)");
                case "log10": return step(new Equation(f.arg, new Pow(new Num(10), r)),
                        "Beidseitiges Potenzieren mit 10^…");
                case "exp": return step(new Equation(f.arg, new Func("ln", r)),
                        "Beidseitiges Logarithmieren (ln)");
                case "sin": return step(new Equation(f.arg, new Func("asin", r)),
                        "Beidseitiges Anwenden von asin");
                case "cos": return step(new Equation(f.arg, new Func("acos", r)),
                        "Beidseitiges Anwenden von acos");
                case "tan": return step(new Equation(f.arg, new Func("atan", r)),
                        "Beidseitiges Anwenden von atan");
                case "asin": return step(new Equation(f.arg, new Func("sin", r)),
                        "Beidseitiges Anwenden von sin");
                case "acos": return step(new Equation(f.arg, new Func("cos", r)),
                        "Beidseitiges Anwenden von cos");
                case "atan": return step(new Equation(f.arg, new Func("tan", r)),
                        "Beidseitiges Anwenden von tan");
                default: return null;
            }
        }
        if (l instanceof Neg) {
            Neg n = (Neg) l;
            if (n.child.contains(target))
                return step(new Equation(n.child, new Neg(r)),
                        "Multiplikation mit −1 auf beiden Seiten");
        }
        return null;
    }

    private static Object[] step(Equation eq, String explanation) {
        return new Object[]{eq, explanation};
    }

    // ------------------------------------------------ Numerisches Loesen
    /**
     * Loest lhs = rhs numerisch nach target (Bisektion mit Vorzeichenwechsel-
     * Suche ueber logarithmisch gestufte Startwerte, positiv und negativ).
     */
    public static double solveNumeric(String target, Equation eq, Map<String, Double> values)
            throws MathException {
        java.util.function.DoubleFunction<Double> f = x -> {
            Map<String, Double> v = new java.util.HashMap<>(values);
            v.put(target, x);
            try {
                double d = eq.lhs.eval(v) - eq.rhs.eval(v);
                return Double.isNaN(d) || Double.isInfinite(d) ? null : d;
            } catch (MathException e) {
                return null;
            }
        };
        // Dicht gestufte Startwerte, damit auch Loesungen nahe an
        // Definitionsgrenzen (z. B. Eiprofil) gefunden werden.
        java.util.List<Double> seedList = new ArrayList<>();
        seedList.add(0.0);
        for (double e = -12; e <= 12; e += 0.125) seedList.add(Math.pow(10, e));
        double[] seeds = seedList.stream().mapToDouble(Double::doubleValue).toArray();
        // Zuerst ganzzahlige Werte pruefen (z. B. Binet-Formel ist nur fuer
        // ganze n reell definiert), dann dicht gestufte reelle Startwerte.
        for (int sign = 1; sign >= -1; sign -= 2) {
            Double prevX = null, prevF = null;
            for (int i = 0; i <= 200; i++) {
                double x = sign * i;
                Double fx = f.apply(x);
                if (fx == null) continue;
                if (fx == 0) return x;
                if (prevF != null && Math.signum(fx) != Math.signum(prevF)) {
                    double root = bisect(f, prevX, x, prevF);
                    Double fr = f.apply(root);
                    if (fr != null && Math.abs(fr) < 1e-6 * Math.max(1, Math.abs(prevF))) return root;
                    // Nur ganzzahlig definiert: linear interpolieren
                    return prevX + (x - prevX) * Math.abs(prevF) / (Math.abs(prevF) + Math.abs(fx));
                }
                prevX = x; prevF = fx;
            }
        }
        for (int sign = 1; sign >= -1; sign -= 2) {
            Double prevX = null, prevF = null;
            for (double seed : seeds) {
                double x = sign * seed;
                Double fx = f.apply(x);
                if (fx == null) continue; // Definitionsluecke ueberspringen
                if (fx == 0) return x;
                if (prevF != null && Math.signum(fx) != Math.signum(prevF)) {
                    return bisect(f, prevX, x, prevF);
                }
                prevX = x; prevF = fx;
            }
        }
        throw new MathException("Für '" + target + "' wurde mit den eingegebenen Werten "
                + "keine reelle Lösung gefunden. Bitte Eingaben prüfen.");
    }

    private static double bisect(java.util.function.DoubleFunction<Double> f,
                                 double a, double b, double fa) {
        for (int i = 0; i < 200; i++) {
            double mid = (a + b) / 2;
            Double fm = f.apply(mid);
            if (fm == null) {
                // Definitionsluecke: Viertelstellen sondieren
                boolean moved = false;
                for (double frac : new double[]{0.25, 0.75, 0.125, 0.375, 0.625, 0.875}) {
                    double probe = a + (b - a) * frac;
                    Double fp = f.apply(probe);
                    if (fp == null) continue;
                    if (fp == 0) return probe;
                    if (Math.signum(fp) == Math.signum(fa)) { a = probe; fa = fp; }
                    else b = probe;
                    moved = true;
                    break;
                }
                if (!moved) b = mid;
                continue;
            }
            if (fm == 0 || Math.abs(b - a) < 1e-14 * Math.max(1, Math.abs(mid))) return mid;
            if (Math.signum(fm) == Math.signum(fa)) { a = mid; fa = fm; }
            else b = mid;
        }
        return (a + b) / 2;
    }
}
