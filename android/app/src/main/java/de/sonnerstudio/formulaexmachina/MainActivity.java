package de.sonnerstudio.formulaexmachina;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Formula ex Machina fuer Android (Smartphone und Tablet).
 * Smartphone: Liste -> Detail. Tablet (ab 840 dp Breite): zweispaltig
 * wie die macOS-Version. Komplett offline, keine Berechtigungen.
 */
public class MainActivity extends Activity {
    private static final String VERSION = "0.1.0";
    private static final int GOLD = Color.rgb(255, 215, 0);
    private static final int BLUE = Color.rgb(10, 132, 255);

    private Catalog catalog;
    private SharedPreferences prefs;
    private String lang = "de";
    private boolean dark = true;
    private boolean tablet = false;
    private boolean detailOpen = false;
    private boolean favoritesOnly = false;
    private String selectedCategory = null; // null = alle
    private String searchQuery = "";
    private String selectedFormulaId = "phys_dyn_newton2";
    private String targetSymbol = "m";
    private String targetUnit = "kg";
    private final Map<String, String> inputs = new HashMap<>();
    private final Map<String, String> inputUnits = new HashMap<>();
    private final Set<String> favorites = new HashSet<>();

    private LinearLayout listContainer;
    private LinearLayout chipsContainer;
    private TextView countLabel;
    private LinearLayout detailContainer;
    private TextView resultValue, resultFormula, resultError, stepsText;
    private ProfileView profileView;
    private String lastResultText = "";

    // Farben je nach Modus
    private int bg() { return dark ? Color.rgb(2, 6, 23) : Color.rgb(248, 250, 252); }
    private int surface() { return dark ? Color.rgb(15, 23, 42) : Color.WHITE; }
    private int card() { return dark ? Color.rgb(17, 28, 51) : Color.WHITE; }
    private int textColor() { return dark ? Color.rgb(248, 250, 252) : Color.rgb(15, 23, 42); }
    private int secondary() { return dark ? Color.rgb(148, 163, 184) : Color.rgb(100, 116, 139); }
    private int border() { return dark ? Color.rgb(30, 41, 59) : Color.rgb(226, 232, 240); }

    private int dp(float v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
                getResources().getDisplayMetrics());
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences("formula", MODE_PRIVATE);
        lang = prefs.getString("lang", "de");
        dark = prefs.getBoolean("dark", true);
        favorites.addAll(prefs.getStringSet("favorites", new HashSet<>()));
        try {
            catalog = Catalog.load(this);
        } catch (Exception e) {
            TextView tv = new TextView(this);
            tv.setText("Katalog konnte nicht geladen werden: " + e.getMessage());
            tv.setPadding(dp(24), dp(24), dp(24), dp(24));
            setContentView(tv);
            return;
        }
        restoreState();
        buildRoot();
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        buildRoot();
    }

    @Override
    public void onBackPressed() {
        if (!tablet && detailOpen) {
            detailOpen = false;
            buildRoot();
        } else {
            super.onBackPressed();
        }
    }

    private void restoreState() {
        selectedFormulaId = prefs.getString("lastFormula", selectedFormulaId);
        Catalog.Formula f = catalog.find(selectedFormulaId);
        if (f == null) {
            f = catalog.formulas.get(0);
            selectedFormulaId = f.id;
        }
        selectedCategory = prefs.getString("category", null);
        targetSymbol = prefs.getString("target", f.variables.get(0).symbol);
        if (f.variable(targetSymbol) == null) targetSymbol = f.variables.get(0).symbol;
        targetUnit = prefs.getString("targetUnit", f.variable(targetSymbol).defaultUnit);
        loadInputsFor(f, true);
        try {
            JSONObject saved = new JSONObject(prefs.getString("inputs", "{}"));
            for (Catalog.Variable v : f.variables)
                if (saved.has(v.symbol)) inputs.put(v.symbol, saved.getString(v.symbol));
            JSONObject savedUnits = new JSONObject(prefs.getString("inputUnits", "{}"));
            for (Catalog.Variable v : f.variables)
                if (savedUnits.has(v.symbol)) inputUnits.put(v.symbol, savedUnits.getString(v.symbol));
        } catch (Exception ignored) {}
    }

    private void saveState() {
        SharedPreferences.Editor e = prefs.edit();
        e.putString("lang", lang);
        e.putBoolean("dark", dark);
        e.putStringSet("favorites", new HashSet<>(favorites));
        e.putString("lastFormula", selectedFormulaId);
        e.putString("category", selectedCategory);
        e.putString("target", targetSymbol);
        e.putString("targetUnit", targetUnit);
        e.putString("inputs", new JSONObject(inputs).toString());
        e.putString("inputUnits", new JSONObject(inputUnits).toString());
        e.apply();
    }

    // ------------------------------------------------------------ Grundgeruest
    private void buildRoot() {
        float widthDp = getResources().getDisplayMetrics().widthPixels
                / getResources().getDisplayMetrics().density;
        tablet = widthDp >= 840;
        if (tablet) detailOpen = true;

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(bg());
        root.addView(buildHeader());

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.HORIZONTAL);
        content.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        View listPane = buildListPane();
        ScrollView detailScroll = new ScrollView(this);
        detailContainer = new LinearLayout(this);
        detailContainer.setOrientation(LinearLayout.VERTICAL);
        detailContainer.setPadding(dp(16), dp(12), dp(16), dp(32));
        detailScroll.addView(detailContainer);
        detailScroll.setBackgroundColor(bg());

        if (tablet) {
            listPane.setLayoutParams(new LinearLayout.LayoutParams(dp(400),
                    ViewGroup.LayoutParams.MATCH_PARENT));
            detailScroll.setLayoutParams(new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.MATCH_PARENT, 1));
            content.addView(listPane);
            View divider = new View(this);
            divider.setBackgroundColor(border());
            divider.setLayoutParams(new LinearLayout.LayoutParams(dp(1),
                    ViewGroup.LayoutParams.MATCH_PARENT));
            content.addView(divider);
            content.addView(detailScroll);
        } else if (detailOpen) {
            detailScroll.setLayoutParams(new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            content.addView(detailScroll);
        } else {
            listPane.setLayoutParams(new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            content.addView(listPane);
        }
        root.addView(content);
        setContentView(root);
        buildDetail();
        refreshList();
    }

    private View buildHeader() {
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(16), dp(10), dp(12), dp(10));
        header.setBackgroundColor(surface());

        TextView atom = text("⚛", 30, BLUE, true);
        atom.setPadding(0, 0, dp(10), 0);
        header.addView(atom);

        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        TextView brand = text("SONNERSTUDIO", 11, GOLD, true);
        brand.setLetterSpacing(0.18f);
        titles.addView(brand);
        titles.addView(text("Formula ex Machina", 20, textColor(), true));
        titles.addView(text("Android " + VERSION + " · " + catalog.formulas.size() + " "
                + catalog.ui("formulas", lang) + " · " + catalog.ui("offline_badge", lang),
                12, secondary(), false));
        header.addView(titles);

        View spacer = new View(this);
        spacer.setLayoutParams(new LinearLayout.LayoutParams(0, 1, 1));
        header.addView(spacer);

        Catalog.Language current = catalog.language(lang);
        String firstFlag = current != null && current.flag != null
                ? current.flag.split(" ")[0] : "";
        Button langBtn = smallButton(firstFlag + " " + lang.toUpperCase(Locale.ROOT));
        langBtn.setOnClickListener(v -> showLanguageDialog());
        header.addView(langBtn);
        Button themeBtn = smallButton(dark ? "☀" : "☾");
        themeBtn.setOnClickListener(v -> {
            dark = !dark;
            saveState();
            buildRoot();
        });
        header.addView(themeBtn);
        return header;
    }

    private View buildListPane() {
        LinearLayout pane = new LinearLayout(this);
        pane.setOrientation(LinearLayout.VERTICAL);
        pane.setBackgroundColor(bg());

        ImageView hero = new ImageView(this);
        hero.setImageResource(R.drawable.hero);
        hero.setScaleType(ImageView.ScaleType.CENTER_CROP);
        hero.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(tablet ? 110 : 76)));
        pane.addView(hero);

        EditText search = new EditText(this);
        search.setHint(catalog.ui("search_placeholder", lang));
        search.setText(searchQuery);
        search.setSelection(searchQuery.length());
        search.setSingleLine(true);
        search.setTextColor(textColor());
        search.setHintTextColor(secondary());
        search.setBackground(cardBackground());
        search.setPadding(dp(14), dp(10), dp(14), dp(10));
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sp.setMargins(dp(12), dp(12), dp(12), dp(8));
        search.setLayoutParams(sp);
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            public void onTextChanged(CharSequence s, int a, int b, int c) {
                searchQuery = s.toString();
                refreshList();
            }
            public void afterTextChanged(Editable s) {}
        });
        pane.addView(search);

        HorizontalScrollView chipScroll = new HorizontalScrollView(this);
        chipScroll.setHorizontalScrollBarEnabled(false);
        chipsContainer = new LinearLayout(this);
        chipsContainer.setOrientation(LinearLayout.HORIZONTAL);
        chipsContainer.setPadding(dp(12), dp(2), dp(12), dp(6));
        chipScroll.addView(chipsContainer);
        pane.addView(chipScroll);
        buildChips();

        countLabel = text("", 12, secondary(), false);
        countLabel.setPadding(dp(16), dp(2), dp(16), dp(6));
        pane.addView(countLabel);

        ScrollView scroll = new ScrollView(this);
        scroll.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        listContainer = new LinearLayout(this);
        listContainer.setOrientation(LinearLayout.VERTICAL);
        listContainer.setPadding(dp(12), 0, dp(12), dp(24));
        scroll.addView(listContainer);
        pane.addView(scroll);
        return pane;
    }

    private void buildChips() {
        if (chipsContainer == null) return;
        chipsContainer.removeAllViews();
        chipsContainer.addView(chip(catalog.ui("formulas", lang) + " · " + catalog.formulas.size(),
                selectedCategory == null && !favoritesOnly, () -> {
                    selectedCategory = null;
                    favoritesOnly = false;
                    saveState(); buildChips(); refreshList();
                }));
        chipsContainer.addView(chip("★ " + favorites.size(), favoritesOnly, () -> {
            favoritesOnly = true;
            selectedCategory = null;
            saveState(); buildChips(); refreshList();
        }));
        for (Catalog.Category cat : catalog.categories) {
            boolean active = cat.name.equals(selectedCategory) && !favoritesOnly;
            chipsContainer.addView(chip(categoryIcon(cat.id) + " " + catalog.categoryName(cat.name, lang),
                    active, () -> {
                        selectedCategory = cat.name;
                        favoritesOnly = false;
                        saveState(); buildChips(); refreshList();
                    }));
        }
    }

    private String categoryIcon(String id) {
        if (id == null) return "ƒ";
        switch (id) {
            case "mathematics": return "∑";
            case "physics": return "⚛";
            case "astronomy": return "✦";
            case "chemistry": return "⚗";
            case "biology": return "❧";
            case "electrical": return "ϟ";
            case "engineering": return "⚙";
            case "cs": return "⌘";
            case "finance": return "↗";
            default: return "ƒ";
        }
    }

    private List<Catalog.Formula> filteredFormulas() {
        List<Catalog.Formula> out = new ArrayList<>();
        String q = searchQuery.trim().toLowerCase(Locale.ROOT);
        for (Catalog.Formula f : catalog.formulas) {
            if (favoritesOnly && !favorites.contains(f.id)) continue;
            if (selectedCategory != null && !f.category.equals(selectedCategory)) continue;
            if (!q.isEmpty()) {
                StringBuilder hay = new StringBuilder();
                hay.append(f.name).append(' ').append(catalog.formulaName(f, lang)).append(' ')
                        .append(f.category).append(' ').append(catalog.categoryName(f.category, lang)).append(' ')
                        .append(f.subcategory).append(' ').append(catalog.subcategoryName(f.subcategory, lang)).append(' ')
                        .append(f.rawEquation).append(' ').append(f.description).append(' ');
                for (Catalog.Variable v : f.variables)
                    hay.append(v.symbol).append(' ').append(v.name).append(' ');
                if (!hay.toString().toLowerCase(Locale.ROOT).contains(q)) continue;
            }
            out.add(f);
        }
        return out;
    }

    private void refreshList() {
        if (listContainer == null) return;
        listContainer.removeAllViews();
        List<Catalog.Formula> list = filteredFormulas();
        if (countLabel != null)
            countLabel.setText(list.size() + " " + catalog.ui("formulas", lang));
        String lastGroup = null;
        for (Catalog.Formula f : list) {
            String group = catalog.categoryName(f.category, lang) + " · "
                    + catalog.subcategoryName(f.subcategory, lang);
            if (!group.equals(lastGroup)) {
                lastGroup = group;
                TextView header = text(group.toUpperCase(Locale.ROOT), 11, secondary(), true);
                header.setLetterSpacing(0.08f);
                header.setPadding(dp(4), dp(14), dp(4), dp(6));
                listContainer.addView(header);
            }
            listContainer.addView(formulaCard(f));
        }
        if (list.isEmpty()) {
            TextView empty = text(catalog.ui("no_formula_selected_desc", lang), 14, secondary(), false);
            empty.setPadding(dp(8), dp(24), dp(8), dp(8));
            listContainer.addView(empty);
        }
    }

    private View formulaCard(Catalog.Formula f) {
        LinearLayout cardView = new LinearLayout(this);
        cardView.setOrientation(LinearLayout.VERTICAL);
        cardView.setPadding(dp(14), dp(10), dp(8), dp(10));
        boolean selected = f.id.equals(selectedFormulaId);
        GradientDrawable bgd = new GradientDrawable();
        bgd.setCornerRadius(dp(14));
        bgd.setColor(card());
        bgd.setStroke(dp(selected ? 2 : 1), selected ? GOLD : border());
        cardView.setBackground(bgd);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, 0, dp(8));
        cardView.setLayoutParams(lp);
        cardView.setOnClickListener(v -> selectFormula(f.id, true));

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView name = text(catalog.formulaName(f, lang), 16, textColor(), true);
        name.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        top.addView(name);
        Button star = smallButton(favorites.contains(f.id) ? "★" : "☆");
        star.setTextColor(favorites.contains(f.id) ? GOLD : secondary());
        star.setOnClickListener(v -> toggleFavorite(f.id));
        top.addView(star);
        cardView.addView(top);

        TextView eq = text(prettyEquation(f.rawEquation), 14, dark ? GOLD : BLUE, false);
        eq.setTypeface(Typeface.MONOSPACE);
        eq.setPadding(0, dp(3), dp(6), 0);
        cardView.addView(eq);
        return cardView;
    }

    private String prettyEquation(String raw) {
        try {
            return Engine.parseEquation(raw).pretty();
        } catch (Exception e) {
            return raw;
        }
    }

    private void toggleFavorite(String id) {
        if (!favorites.remove(id)) favorites.add(id);
        saveState();
        buildChips();
        refreshList();
        buildDetail();
    }

    private void selectFormula(String id, boolean openDetail) {
        Catalog.Formula f = catalog.find(id);
        if (f == null) return;
        selectedFormulaId = id;
        targetSymbol = f.variables.get(0).symbol;
        targetUnit = f.variables.get(0).defaultUnit;
        loadInputsFor(f, false);
        if (openDetail && !tablet) detailOpen = true;
        saveState();
        if (!tablet && detailOpen) buildRoot();
        else {
            refreshList();
            buildDetail();
        }
    }

    private void loadInputsFor(Catalog.Formula f, boolean keepExisting) {
        if (!keepExisting) {
            inputs.clear();
            inputUnits.clear();
        }
        for (Catalog.Variable v : f.variables) {
            inputUnits.put(v.symbol, v.defaultUnit);
            if (!inputs.containsKey(v.symbol))
                inputs.put(v.symbol, f.examples.getOrDefault(v.symbol, defaultValue(v)));
        }
    }

    private String defaultValue(Catalog.Variable v) {
        switch (v.symbol) {
            case "g": return "9.81";
            case "T": case "TH": case "TK": return "300";
            case "rho": return v.defaultUnit.contains("g/") ? "1.05" : "1000";
            case "F": return "100";
            case "a": return "5";
            case "m": return "10";
            case "r": case "R": return "2";
            case "n": return "10";
            case "p": return v.defaultUnit.equals("%") ? "5" : "10";
            default: return "10";
        }
    }

    // ------------------------------------------------------------ Detail
    private void buildDetail() {
        if (detailContainer == null) return;
        detailContainer.removeAllViews();
        profileView = null;
        Catalog.Formula f = catalog.find(selectedFormulaId);
        if (f == null) return;

        if (!tablet) {
            Button back = smallButton("‹ " + catalog.ui("formulas", lang));
            back.setOnClickListener(v -> {
                detailOpen = false;
                buildRoot();
            });
            LinearLayout row = new LinearLayout(this);
            row.addView(back);
            detailContainer.addView(row);
        }

        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = text(catalog.formulaName(f, lang), 24, textColor(), true);
        title.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        titleRow.addView(title);
        Button star = smallButton(favorites.contains(f.id) ? "★" : "☆");
        star.setTextSize(22);
        star.setTextColor(favorites.contains(f.id) ? GOLD : secondary());
        star.setOnClickListener(v -> toggleFavorite(f.id));
        titleRow.addView(star);
        detailContainer.addView(titleRow);

        TextView meta = text(catalog.categoryName(f.category, lang) + " · "
                + catalog.subcategoryName(f.subcategory, lang), 13, secondary(), false);
        meta.setPadding(0, dp(2), 0, dp(12));
        detailContainer.addView(meta);

        // Gleichung
        LinearLayout eqCard = cardLayout();
        TextView eq = text(prettyEquation(f.rawEquation), 21, dark ? GOLD : BLUE, true);
        eq.setTypeface(Typeface.MONOSPACE);
        eq.setGravity(Gravity.CENTER);
        eqCard.addView(eq);
        detailContainer.addView(eqCard);

        if (f.id.startsWith("math_egg") || f.id.startsWith("phys_vortex")) {
            profileView = new ProfileView(this);
            profileView.setLayoutParams(new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            LinearLayout profileCard = cardLayout();
            profileCard.addView(profileView);
            detailContainer.addView(profileCard);
        }

        TextView desc = text(catalog.formulaDescription(f, lang), 15, textColor(), false);
        desc.setPadding(dp(2), dp(4), dp(2), dp(14));
        desc.setLineSpacing(0, 1.25f);
        detailContainer.addView(desc);

        // Zielvariable
        detailContainer.addView(sectionLabel(catalog.ui("rearrange_for", lang)));
        HorizontalScrollView targetScroll = new HorizontalScrollView(this);
        targetScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout targetRow = new LinearLayout(this);
        targetRow.setOrientation(LinearLayout.HORIZONTAL);
        targetRow.setPadding(0, dp(4), 0, dp(10));
        for (Catalog.Variable v : f.variables) {
            targetRow.addView(chip(Engine.displaySymbol(v.symbol),
                    v.symbol.equals(targetSymbol), () -> setTarget(f, v.symbol)));
        }
        targetScroll.addView(targetRow);
        detailContainer.addView(targetScroll);

        // Eingaben
        detailContainer.addView(sectionLabel(catalog.ui("input_values", lang)));
        boolean anyInput = false;
        for (Catalog.Variable v : f.variables) {
            if (v.symbol.equals(targetSymbol)) continue;
            anyInput = true;
            detailContainer.addView(inputRow(f, v));
        }
        if (!anyInput) {
            TextView none = text(catalog.ui("no_additional_inputs_needed", lang), 14, secondary(), false);
            none.setPadding(dp(2), dp(6), dp(2), dp(10));
            detailContainer.addView(none);
        }

        // Ergebnis
        LinearLayout resultCard = cardLayout();
        resultCard.addView(sectionLabel(catalog.ui("calculated_result", lang)));
        LinearLayout resultRow = new LinearLayout(this);
        resultRow.setOrientation(LinearLayout.HORIZONTAL);
        resultRow.setGravity(Gravity.CENTER_VERTICAL);
        resultValue = text("—", 26, dark ? GOLD : BLUE, true);
        resultValue.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        resultRow.addView(resultValue);
        Catalog.Variable targetVar = f.variable(targetSymbol);
        if (targetVar != null) {
            Spinner unitSpinner = unitSpinner(targetVar, targetUnit, unit -> {
                targetUnit = unit;
                saveState();
                recalculate();
            });
            resultRow.addView(unitSpinner);
        }
        resultCard.addView(resultRow);
        resultFormula = text("", 15, textColor(), false);
        resultFormula.setTypeface(Typeface.MONOSPACE);
        resultFormula.setPadding(0, dp(6), 0, 0);
        resultCard.addView(resultFormula);
        resultError = text("", 14, Color.rgb(248, 113, 113), false);
        resultError.setPadding(0, dp(6), 0, 0);
        resultCard.addView(resultError);
        Button copy = smallButton(catalog.ui("copy_result", lang));
        copy.setOnClickListener(v -> copyResult());
        LinearLayout copyRow = new LinearLayout(this);
        copyRow.setPadding(0, dp(10), 0, 0);
        copyRow.addView(copy);
        resultCard.addView(copyRow);
        detailContainer.addView(resultCard);

        // Loesungsweg
        detailContainer.addView(sectionLabel(catalog.ui("solution_steps", lang)));
        stepsText = text("", 14, secondary(), false);
        stepsText.setTypeface(Typeface.MONOSPACE);
        stepsText.setLineSpacing(0, 1.35f);
        stepsText.setPadding(dp(2), dp(6), dp(2), dp(16));
        detailContainer.addView(stepsText);

        TextView footer = text(catalog.ui("footer_developed_by", lang), 12, secondary(), false);
        footer.setGravity(Gravity.CENTER);
        footer.setPadding(0, dp(12), 0, 0);
        detailContainer.addView(footer);

        recalculate();
    }

    private void setTarget(Catalog.Formula f, String symbol) {
        if (symbol.equals(targetSymbol)) return;
        String old = targetSymbol;
        targetSymbol = symbol;
        Catalog.Variable v = f.variable(symbol);
        if (v != null) targetUnit = v.defaultUnit;
        if (inputs.get(old) == null || inputs.get(old).isEmpty())
            inputs.put(old, "10");
        saveState();
        buildDetail();
    }

    private View inputRow(Catalog.Formula f, Catalog.Variable v) {
        LinearLayout row = cardLayout();
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout labelCol = new LinearLayout(this);
        labelCol.setOrientation(LinearLayout.VERTICAL);
        labelCol.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        labelCol.addView(text(Engine.displaySymbol(v.symbol), 18, dark ? GOLD : BLUE, true));
        labelCol.addView(text(catalog.variableName(v, lang), 12, secondary(), false));
        row.addView(labelCol);

        EditText edit = new EditText(this);
        edit.setText(inputs.getOrDefault(v.symbol, ""));
        edit.setHint(catalog.ui("enter_value", lang));
        edit.setSingleLine(true);
        edit.setGravity(Gravity.END);
        edit.setTextColor(textColor());
        edit.setHintTextColor(secondary());
        edit.setBackgroundColor(Color.TRANSPARENT);
        edit.setInputType(InputType.TYPE_CLASS_NUMBER
                | InputType.TYPE_NUMBER_FLAG_DECIMAL | InputType.TYPE_NUMBER_FLAG_SIGNED);
        edit.setLayoutParams(new LinearLayout.LayoutParams(dp(120),
                ViewGroup.LayoutParams.WRAP_CONTENT));
        edit.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            public void onTextChanged(CharSequence s, int a, int b, int c) {
                inputs.put(v.symbol, s.toString());
                saveState();
                recalculate();
            }
            public void afterTextChanged(Editable s) {}
        });
        row.addView(edit);

        Spinner spinner = unitSpinner(v, inputUnits.getOrDefault(v.symbol, v.defaultUnit), unit -> {
            inputUnits.put(v.symbol, unit);
            saveState();
            recalculate();
        });
        row.addView(spinner);
        return row;
    }

    private interface UnitListener { void onUnit(String unit); }

    private Spinner unitSpinner(Catalog.Variable v, String selected, UnitListener listener) {
        List<Catalog.Unit> units = Catalog.unitsFor(v);
        List<String> symbols = new ArrayList<>();
        for (Catalog.Unit u : units) symbols.add(u.symbol);
        Spinner spinner = new Spinner(this);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_item, symbols);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(adapter);
        int idx = symbols.indexOf(selected);
        if (idx >= 0) spinner.setSelection(idx);
        spinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            private boolean first = true;
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (view instanceof TextView) ((TextView) view).setTextColor(textColor());
                if (first) { first = false; return; }
                listener.onUnit(symbols.get(position));
            }
            public void onNothingSelected(AdapterView<?> parent) {}
        });
        return spinner;
    }

    // ------------------------------------------------------------ Rechnung
    private void recalculate() {
        if (resultValue == null) return;
        Catalog.Formula f = catalog.find(selectedFormulaId);
        if (f == null) return;
        Catalog.Variable targetVar = f.variable(targetSymbol);
        Map<String, Double> values = new HashMap<>();
        for (Catalog.Variable v : f.variables) {
            if (v.symbol.equals(targetSymbol)) continue;
            String raw = inputs.getOrDefault(v.symbol, "").trim().replace(',', '.');
            double parsed;
            try {
                parsed = Double.parseDouble(raw);
            } catch (NumberFormatException e) {
                showError(catalog.ui("missing_inputs", lang));
                updateProfile(f, values, Double.NaN);
                return;
            }
            values.put(v.symbol, Catalog.toDefault(parsed,
                    inputUnits.getOrDefault(v.symbol, v.defaultUnit), v));
        }
        try {
            Engine.Equation eq = Engine.parseEquation(f.rawEquation);
            Engine.Isolation iso = Engine.isolate(targetSymbol, eq);
            double resultDefault;
            String rearranged;
            if (iso.numeric) {
                resultDefault = Engine.solveNumeric(targetSymbol, eq, values);
                rearranged = Engine.displaySymbol(targetSymbol) + " = "
                        + Engine.formatDisplay(resultDefault, lang.equals("de"))
                        + (targetVar != null ? " " + targetVar.defaultUnit : "");
            } else {
                resultDefault = iso.expression.eval(values);
                rearranged = Engine.displaySymbol(targetSymbol) + " = " + iso.expression.pretty();
            }
            if (Double.isNaN(resultDefault) || Double.isInfinite(resultDefault))
                throw new Engine.MathException("Das Ergebnis ist nicht endlich. Bitte Eingaben prüfen.");
            double shown = targetVar != null
                    ? Catalog.fromDefault(resultDefault, targetUnit, targetVar) : resultDefault;
            boolean german = lang.equals("de");
            resultValue.setText(Engine.displaySymbol(targetSymbol) + " = "
                    + Engine.formatDisplay(shown, german) + " " + targetUnit);
            resultFormula.setText(catalog.ui("rearranged_formula", lang) + " " + rearranged);
            resultError.setText("");
            lastResultText = Engine.displaySymbol(targetSymbol) + " = "
                    + Engine.formatDisplay(shown, german) + " " + targetUnit
                    + "  (" + catalog.formulaName(f, lang) + ")";
            StringBuilder sb = new StringBuilder();
            int n = 1;
            for (Engine.Step step : iso.steps) {
                sb.append(n++).append(". ").append(step.explanation).append('\n')
                        .append("   ").append(step.equation.pretty()).append('\n');
            }
            if (iso.numeric) {
                sb.append(n).append(". Ergebnis\n   ")
                        .append(Engine.displaySymbol(targetSymbol)).append(" = ")
                        .append(Engine.formatDisplay(resultDefault, german))
                        .append(targetVar != null ? " " + targetVar.defaultUnit : "").append('\n');
            }
            stepsText.setText(sb.toString().trim());
            updateProfile(f, values, resultDefault);
        } catch (Engine.MathException e) {
            showError(e.getMessage());
            updateProfile(f, values, Double.NaN);
        }
    }

    private void showError(String message) {
        resultValue.setText("—");
        resultFormula.setText("");
        resultError.setText(message);
        stepsText.setText("");
        lastResultText = "";
    }

    private void updateProfile(Catalog.Formula f, Map<String, Double> values, double result) {
        if (profileView == null) return;
        Map<String, Double> all = new HashMap<>(values);
        if (!Double.isNaN(result)) all.put(targetSymbol, result);
        if (f.id.startsWith("math_egg")) {
            double L = all.getOrDefault("L", all.getOrDefault("a", 28.5) * 2);
            double B = all.getOrDefault("B", all.getOrDefault("b", 22.0) * 2);
            double w = all.getOrDefault("w", 3.0);
            // Werte stehen in der Standardeinheit (mm); falls Meter, umrechnen
            if (L < 2) L *= 1000;
            if (B < 2) B *= 1000;
            if (Math.abs(w) < 0.1 && w != 0) w *= 1000;
            profileView.showEgg(L, B, w, dark);
        } else if (f.id.startsWith("phys_vortex")) {
            double gamma = all.getOrDefault("Gamma", Double.NaN);
            double rc = all.getOrDefault("rc", 0.05);
            double vmax = all.getOrDefault("vmax", Double.NaN);
            if (Double.isNaN(gamma) && !Double.isNaN(vmax))
                gamma = 2 * Math.PI * rc * vmax;
            if (Double.isNaN(gamma)) gamma = 0.6283;
            profileView.showVortex(gamma, rc, dark);
        }
    }

    private void copyResult() {
        if (lastResultText.isEmpty()) return;
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        cm.setPrimaryClip(ClipData.newPlainText("Formula ex Machina", lastResultText));
        Toast.makeText(this, catalog.ui("copied", lang), Toast.LENGTH_SHORT).show();
    }

    private void showLanguageDialog() {
        String[] items = new String[catalog.languages.size()];
        int checked = 0;
        for (int i = 0; i < catalog.languages.size(); i++) {
            items[i] = catalog.languages.get(i).display();
            if (catalog.languages.get(i).code.equals(lang)) checked = i;
        }
        new AlertDialog.Builder(this)
                .setTitle(catalog.ui("settings_select_language", lang))
                .setSingleChoiceItems(items, checked, (dialog, which) -> {
                    lang = catalog.languages.get(which).code;
                    saveState();
                    dialog.dismiss();
                    buildRoot();
                })
                .show();
    }

    // ------------------------------------------------------------ Bausteine
    private TextView text(String s, float sizeSp, int color, boolean bold) {
        TextView tv = new TextView(this);
        tv.setText(s);
        tv.setTextSize(sizeSp);
        tv.setTextColor(color);
        if (bold) tv.setTypeface(Typeface.DEFAULT_BOLD);
        return tv;
    }

    private TextView sectionLabel(String s) {
        TextView tv = text(s, 13, secondary(), true);
        tv.setLetterSpacing(0.06f);
        tv.setPadding(dp(2), dp(10), dp(2), dp(4));
        return tv;
    }

    private GradientDrawable cardBackground() {
        GradientDrawable d = new GradientDrawable();
        d.setCornerRadius(dp(14));
        d.setColor(card());
        d.setStroke(dp(1), border());
        return d;
    }

    private LinearLayout cardLayout() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(dp(14), dp(12), dp(14), dp(12));
        layout.setBackground(cardBackground());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, 0, dp(10));
        layout.setLayoutParams(lp);
        return layout;
    }

    private Button smallButton(String label) {
        Button b = new Button(this);
        b.setText(label);
        b.setTextColor(textColor());
        b.setAllCaps(false);
        b.setBackground(cardBackground());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(dp(4), 0, 0, 0);
        b.setLayoutParams(lp);
        b.setPadding(dp(12), dp(6), dp(12), dp(6));
        b.setMinHeight(dp(40));
        b.setMinimumWidth(0);
        b.setMinWidth(0);
        return b;
    }

    private Button chip(String label, boolean active, Runnable action) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextSize(13);
        GradientDrawable d = new GradientDrawable();
        d.setCornerRadius(dp(20));
        d.setColor(active ? GOLD : card());
        d.setStroke(dp(1), active ? GOLD : border());
        b.setBackground(d);
        b.setTextColor(active ? Color.rgb(2, 6, 23) : textColor());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, dp(8), 0);
        b.setLayoutParams(lp);
        b.setPadding(dp(14), dp(6), dp(14), dp(6));
        b.setMinHeight(dp(40));
        b.setMinimumWidth(0);
        b.setMinWidth(0);
        b.setOnClickListener(v -> action.run());
        return b;
    }
}
