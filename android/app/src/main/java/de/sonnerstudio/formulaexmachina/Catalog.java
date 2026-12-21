package de.sonnerstudio.formulaexmachina;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/** Formelkatalog, Sprachen und Einheiten – geladen aus den JSON-Assets,
 *  die aus den Swift-Quellen des Repositories erzeugt wurden. */
public final class Catalog {
    public static final class Variable {
        public String symbol, name, defaultUnit, unitCategory;
    }

    public static final class Formula {
        public String id, name, category, subcategory, rawEquation, latex, description;
        public final List<Variable> variables = new ArrayList<>();
        public final Map<String, String> nameI18n = new HashMap<>();
        public final Map<String, String> descriptionI18n = new HashMap<>();
        public final Map<String, String> examples = new HashMap<>();

        public Variable variable(String symbol) {
            for (Variable v : variables) if (v.symbol.equals(symbol)) return v;
            return null;
        }
    }

    public static final class Category {
        public String id, name, icon;
        public final List<String> subcategories = new ArrayList<>();
    }

    public static final class Language {
        public String code, name, nativeName, flag;
        public String display() { return flag + "  " + name + " (" + nativeName + ")"; }
    }

    public final List<Category> categories = new ArrayList<>();
    public final List<Formula> formulas = new ArrayList<>();
    public final List<Language> languages = new ArrayList<>();
    public String sourceVersion = "";
    private final Map<String, Map<String, String>> ui = new HashMap<>();
    private final Map<String, Map<String, String>> subcategoryI18n = new HashMap<>();
    private final Map<String, Map<String, String>> variableI18n = new HashMap<>();

    public Formula find(String id) {
        for (Formula f : formulas) if (f.id.equals(id)) return f;
        return null;
    }

    public Language language(String code) {
        for (Language l : languages) if (l.code.equals(code)) return l;
        return languages.isEmpty() ? null : languages.get(0);
    }

    /** UI-Text in der gewaehlten Sprache, Fallback Englisch, dann Deutsch. */
    public String ui(String key, String lang) {
        Map<String, String> m = ui.get(lang);
        if (m != null && m.containsKey(key)) return m.get(key);
        m = ui.get("en");
        if (m != null && m.containsKey(key)) return m.get(key);
        m = ui.get("de");
        if (m != null && m.containsKey(key)) return m.get(key);
        return key;
    }

    private static final Map<String, String> CATEGORY_KEYS = new HashMap<>();
    static {
        CATEGORY_KEYS.put("Physik", "cat_physics");
        CATEGORY_KEYS.put("Mathematik", "cat_math");
        CATEGORY_KEYS.put("Astronomie & Astrophysik", "cat_astronomy");
        CATEGORY_KEYS.put("Elektrotechnik", "cat_electrical");
        CATEGORY_KEYS.put("Chemie", "cat_chemistry");
        CATEGORY_KEYS.put("Biologie & Biophysik", "cat_biology");
        CATEGORY_KEYS.put("Maschinenbau & Statik", "cat_engineering");
        CATEGORY_KEYS.put("Finanzmathematik", "cat_finance");
        CATEGORY_KEYS.put("Informatik & Information", "cat_cs");
    }

    public String categoryName(String name, String lang) {
        String key = CATEGORY_KEYS.get(name);
        return key == null ? name : ui(key, lang);
    }

    public String subcategoryName(String name, String lang) {
        if ("de".equals(lang)) return name;
        Map<String, String> m = subcategoryI18n.get(name);
        if (m == null) return name;
        String v = m.get(lang);
        return v != null ? v : m.getOrDefault("en", name);
    }

    public String formulaName(Formula f, String lang) {
        if ("de".equals(lang)) return f.name;
        String v = f.nameI18n.get(lang);
        return v != null ? v : f.nameI18n.getOrDefault("en", f.name);
    }

    public String formulaDescription(Formula f, String lang) {
        if ("de".equals(lang)) return f.description;
        String v = f.descriptionI18n.get(lang);
        return v != null ? v : f.descriptionI18n.getOrDefault("en", f.description);
    }

    public String variableName(Variable v, String lang) {
        if ("de".equals(lang)) return v.name;
        Map<String, String> m = variableI18n.get(v.symbol);
        if (m == null) return v.name;
        String s = m.get(lang);
        return s != null ? s : m.getOrDefault("en", v.name);
    }

    // ------------------------------------------------------------ Laden
    public static Catalog load(Context context) throws Exception {
        Catalog c = new Catalog();
        JSONObject root = new JSONObject(readAsset(context, "catalog.json"));
        c.sourceVersion = root.optString("sourceVersion");
        JSONArray cats = root.getJSONArray("categories");
        for (int i = 0; i < cats.length(); i++) {
            JSONObject o = cats.getJSONObject(i);
            Category cat = new Category();
            cat.id = o.optString("id");
            cat.name = o.optString("name");
            cat.icon = o.optString("icon");
            JSONArray subs = o.optJSONArray("subcategories");
            if (subs != null) for (int j = 0; j < subs.length(); j++) cat.subcategories.add(subs.getString(j));
            c.categories.add(cat);
        }
        JSONArray forms = root.getJSONArray("formulas");
        for (int i = 0; i < forms.length(); i++) {
            JSONObject o = forms.getJSONObject(i);
            Formula f = new Formula();
            f.id = o.optString("id");
            f.name = o.optString("name");
            f.category = o.optString("category");
            f.subcategory = o.optString("subcategory");
            f.rawEquation = o.optString("rawEquation");
            f.latex = o.optString("latex");
            f.description = o.optString("description");
            JSONArray vars = o.optJSONArray("variables");
            if (vars != null) for (int j = 0; j < vars.length(); j++) {
                JSONObject vo = vars.getJSONObject(j);
                Variable v = new Variable();
                v.symbol = vo.optString("symbol");
                v.name = vo.optString("name");
                v.defaultUnit = vo.optString("defaultUnit");
                v.unitCategory = vo.optString("unitCategory", "dimensionless");
                f.variables.add(v);
            }
            readStringMap(o.optJSONObject("name_i18n"), f.nameI18n);
            readStringMap(o.optJSONObject("description_i18n"), f.descriptionI18n);
            readStringMap(o.optJSONObject("examples"), f.examples);
            c.formulas.add(f);
        }

        JSONObject i18n = new JSONObject(readAsset(context, "i18n.json"));
        JSONArray langs = i18n.getJSONArray("languages");
        for (int i = 0; i < langs.length(); i++) {
            JSONObject o = langs.getJSONObject(i);
            Language l = new Language();
            l.code = o.optString("code");
            l.name = o.optString("name");
            l.nativeName = o.optString("nativeName");
            l.flag = o.optString("flag");
            c.languages.add(l);
        }
        JSONObject uiObj = i18n.getJSONObject("ui");
        for (Iterator<String> it = uiObj.keys(); it.hasNext(); ) {
            String code = it.next();
            Map<String, String> m = new HashMap<>();
            readStringMap(uiObj.optJSONObject(code), m);
            c.ui.put(code, m);
        }
        readNested(i18n.optJSONObject("subcategories"), c.subcategoryI18n);
        readNested(i18n.optJSONObject("variableNames"), c.variableI18n);
        return c;
    }

    private static void readStringMap(JSONObject o, Map<String, String> out) {
        if (o == null) return;
        for (Iterator<String> it = o.keys(); it.hasNext(); ) {
            String k = it.next();
            out.put(k, o.optString(k));
        }
    }

    private static void readNested(JSONObject o, Map<String, Map<String, String>> out) {
        if (o == null) return;
        for (Iterator<String> it = o.keys(); it.hasNext(); ) {
            String k = it.next();
            Map<String, String> m = new HashMap<>();
            readStringMap(o.optJSONObject(k), m);
            out.put(k, m);
        }
    }

    private static String readAsset(Context context, String name) throws Exception {
        try (InputStream in = context.getAssets().open(name);
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            return out.toString(StandardCharsets.UTF_8.name());
        }
    }

    // ------------------------------------------------------------ Einheiten
    public static final class Unit {
        public final String symbol;
        public final double factorToBase;
        public final double offsetToBase;
        Unit(String symbol, double factor) { this(symbol, factor, 0); }
        Unit(String symbol, double factor, double offset) {
            this.symbol = symbol; this.factorToBase = factor; this.offsetToBase = offset;
        }
    }

    private static final Map<String, List<Unit>> UNITS = new HashMap<>();
    private static void def(String category, Object... symbolFactor) {
        List<Unit> list = new ArrayList<>();
        for (int i = 0; i < symbolFactor.length; i += 2)
            list.add(new Unit((String) symbolFactor[i], ((Number) symbolFactor[i + 1]).doubleValue()));
        UNITS.put(category, list);
    }
    static {
        def("length", "m", 1, "km", 1000, "cm", 0.01, "mm", 0.001, "in", 0.0254, "ft", 0.3048, "mi", 1609.344);
        def("area", "m²", 1, "cm²", 1e-4, "mm²", 1e-6, "km²", 1e6, "ha", 1e4);
        def("volume", "m³", 1, "l", 1e-3, "ml", 1e-6, "cm³", 1e-6, "mm³", 1e-9);
        def("mass", "kg", 1, "g", 0.001, "mg", 1e-6, "t", 1000, "lb", 0.45359237);
        def("time", "s", 1, "min", 60, "h", 3600, "d", 86400, "ms", 0.001, "a", 31557600);
        def("velocity", "m/s", 1, "km/h", 1.0 / 3.6, "mph", 0.44704, "kn", 0.514444, "km/s", 1000);
        def("acceleration", "m/s²", 1, "g", 9.80665);
        def("force", "N", 1, "kN", 1000);
        def("energy", "J", 1, "kJ", 1000, "MJ", 1e6, "Wh", 3600, "kWh", 3.6e6, "cal", 4.184, "kcal", 4184);
        def("power", "W", 1, "kW", 1000, "MW", 1e6, "PS", 735.49875);
        def("pressure", "Pa", 1, "hPa", 100, "kPa", 1000, "bar", 100000, "mbar", 100, "psi", 6894.757);
        def("electricVoltage", "V", 1, "kV", 1000, "mV", 0.001);
        def("electricCurrent", "A", 1, "mA", 0.001);
        def("electricResistance", "Ω", 1, "kΩ", 1000, "MΩ", 1e6);
        def("dimensionless", "1", 1, "%", 0.01, "‰", 0.001, "ppm", 1e-6);
        def("frequency", "Hz", 1, "kHz", 1000, "MHz", 1e6, "GHz", 1e9, "1/s", 1);
        def("density", "kg/m³", 1, "g/cm³", 1000, "kg/l", 1000, "g/l", 1);
        def("circulation", "m²/s", 1, "cm²/s", 1e-4);
        def("flow", "m³/s", 1, "l/s", 0.001, "l/min", 0.001 / 60, "m³/h", 1.0 / 3600);
        def("amount", "mol", 1, "mmol", 0.001, "kmol", 1000);
        def("concentration", "mol/l", 1, "mol/m³", 0.001, "mmol/l", 0.001);
        def("capacitance", "F", 1, "µF", 1e-6, "nF", 1e-9, "pF", 1e-12);
        def("inductance", "H", 1, "mH", 0.001, "µH", 1e-6);
        def("currency", "€", 1);
        List<Unit> temp = new ArrayList<>();
        temp.add(new Unit("K", 1, 0));
        temp.add(new Unit("°C", 1, 273.15));
        temp.add(new Unit("°F", 5.0 / 9.0, 273.15 - 32.0 * 5.0 / 9.0));
        UNITS.put("temperature", temp);
    }

    /** Kategorie aus Katalogangabe oder aus der Standardeinheit erschliessen. */
    public static String effectiveCategory(Variable v) {
        if (v.unitCategory != null && !v.unitCategory.equals("dimensionless")
                && UNITS.containsKey(v.unitCategory)) return v.unitCategory;
        switch (v.defaultUnit) {
            case "m²": return "area";
            case "m³": case "l": case "ml": case "cm³": case "mm³": return "volume";
            case "Hz": return "frequency";
            case "€": return "currency";
            case "mol": return "amount";
            case "mol/l": case "mol/m³": return "concentration";
            case "kg/m³": case "g/cm³": return "density";
            case "F": return "capacitance";
            case "H": return "inductance";
            case "C": return "charge";
            case "m²/s": return "circulation";
            case "m³/s": return "flow";
            default: return v.unitCategory == null ? "dimensionless" : v.unitCategory;
        }
    }

    public static List<Unit> unitsFor(Variable v) {
        List<Unit> list = UNITS.get(effectiveCategory(v));
        if (list == null) {
            list = new ArrayList<>();
            list.add(new Unit(v.defaultUnit, 1));
            return list;
        }
        boolean hasDefault = false;
        for (Unit u : list) if (u.symbol.equals(v.defaultUnit)) hasDefault = true;
        if (!hasDefault) {
            List<Unit> copy = new ArrayList<>();
            copy.add(new Unit(v.defaultUnit, 1));
            copy.addAll(list);
            return copy;
        }
        return list;
    }

    /** Wert von einer Einheit in die Standardeinheit der Variablen umrechnen. */
    public static double toDefault(double value, String fromUnit, Variable v) {
        return convert(value, fromUnit, v.defaultUnit, v);
    }

    /** Wert aus der Standardeinheit in die Zieleinheit umrechnen. */
    public static double fromDefault(double value, String toUnit, Variable v) {
        return convert(value, v.defaultUnit, toUnit, v);
    }

    private static double convert(double value, String from, String to, Variable v) {
        if (from.equals(to)) return value;
        Unit fu = null, tu = null;
        for (Unit u : unitsFor(v)) {
            if (u.symbol.equals(from)) fu = u;
            if (u.symbol.equals(to)) tu = u;
        }
        if (fu == null || tu == null) return value;
        double base = value * fu.factorToBase + fu.offsetToBase;
        return (base - tu.offsetToBase) / tu.factorToBase;
    }
}
