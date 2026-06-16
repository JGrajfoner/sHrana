package si.uni_lj.fe.tnuv.shrana;

import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.os.CountDownTimer;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class MainActivity extends AppCompatActivity {

    private static final String PREFS_NAME = "shrana_podatki";
    private static final String KEY_RECEPTI = "recepti";
    private static final String KEY_SEZNAM = "nakupovalni_seznam";
    private static final String KEY_KOLEDAR = "koledar";

    private FrameLayout contentFrame;
    private Button tabCalendar, tabShopping, tabRecipes, tabTimers, tabAssistant;

    private final ArrayList<Recipe> recipes = new ArrayList<>();
    private final ArrayList<Recipe> shownRecipes = new ArrayList<>();
    private final ArrayList<ShoppingItem> shoppingItems = new ArrayList<>();
    private final Map<String, String> mealPlan = new HashMap<>();

    private SharedPreferences prefs;
    private CountDownTimer currentTimer;

    private boolean isFavoritesToggleOn = false;
    private String currentSearchQuery = "";
    
    private ActivityResultLauncher<String> imagePickerLauncher;
    private ImageView currentImagePreview;
    private String currentSelectedImageUri;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_main);

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        contentFrame = findViewById(R.id.contentFrame);
        tabCalendar = findViewById(R.id.tabCalendar);
        tabShopping = findViewById(R.id.tabShopping);
        tabRecipes = findViewById(R.id.tabRecipes);
        tabTimers = findViewById(R.id.tabTimers);
        tabAssistant = findViewById(R.id.tabAssistant);

        imagePickerLauncher = registerForActivityResult(new ActivityResultContracts.GetContent(), uri -> {
            if (uri != null) {
                try {
                    getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
                } catch (Exception ignored) {}
                currentSelectedImageUri = uri.toString();
                if (currentImagePreview != null) {
                    currentImagePreview.setImageURI(uri);
                    currentImagePreview.setScaleType(ImageView.ScaleType.CENTER_CROP);
                }
            }
        });

        loadRecipes();
        loadShoppingItems();
        loadMealPlan();

        tabCalendar.setOnClickListener(v -> showCalendar());
        tabShopping.setOnClickListener(v -> showShoppingList());
        tabRecipes.setOnClickListener(v -> showRecipes());
        tabTimers.setOnClickListener(v -> showTimers());
        tabAssistant.setOnClickListener(v -> showAssistant());

        showRecipes();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (currentTimer != null) currentTimer.cancel();
    }

    private void showRecipes() {
        markTab(tabRecipes);
        contentFrame.removeAllViews();
        LinearLayout root = createScreenRoot("Recepti");

        LinearLayout searchRow = new LinearLayout(this);
        searchRow.setOrientation(LinearLayout.HORIZONTAL);
        searchRow.setGravity(Gravity.CENTER_VERTICAL);
        searchRow.setPadding(dp(16), dp(10), dp(16), dp(6));

        EditText search = new EditText(this);
        search.setHint("Išči ...");
        search.setText(currentSearchQuery);
        search.setTextColor(getColorCompat(R.color.shrana_text));
        search.setHintTextColor(getColorCompat(R.color.shrana_border));
        search.setBackgroundResource(R.drawable.bg_input);
        search.setPadding(dp(12), 0, dp(12), 0);
        searchRow.addView(search, new LinearLayout.LayoutParams(0, dp(48), 1));

        ImageButton filterBtn = iconButton(R.drawable.ic_tune_24, "Filtri");
        searchRow.addView(filterBtn, new LinearLayout.LayoutParams(dp(52), dp(48)));

        ImageButton favToggle = iconButton(isFavoritesToggleOn ? R.drawable.ic_favorite_24 : R.drawable.ic_favorite_border_24, "Priljubljeni");
        if (isFavoritesToggleOn) favToggle.setColorFilter(getColorCompat(R.color.shrana_heart));
        searchRow.addView(favToggle, new LinearLayout.LayoutParams(dp(52), dp(48)));
        root.addView(searchRow);

        ListView list = new ListView(this);
        list.setDivider(null);
        RecipeAdapter adapter = new RecipeAdapter(this, getFilteredRecipes());
        list.setAdapter(adapter);
        list.setOnItemClickListener((p, v, pos, id) -> showRecipeDetail(adapter.getItem(pos)));
        root.addView(list, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        LinearLayout bottom = new LinearLayout(this);
        bottom.setGravity(Gravity.END);
        bottom.setPadding(dp(16), dp(8), dp(16), dp(8));
        Button add = yellowButton("Dodaj", R.drawable.ic_add_black_24);
        add.setOnClickListener(v -> showAddOrEditRecipe(null));
        bottom.addView(add, new LinearLayout.LayoutParams(dp(150), dp(48)));
        root.addView(bottom);

        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                currentSearchQuery = s.toString();
                adapter.update(getFilteredRecipes());
            }
            @Override public void afterTextChanged(Editable s) {}
        });

        favToggle.setOnClickListener(v -> {
            isFavoritesToggleOn = !isFavoritesToggleOn;
            favToggle.setImageResource(isFavoritesToggleOn ? R.drawable.ic_favorite_24 : R.drawable.ic_favorite_border_24);
            if (isFavoritesToggleOn) favToggle.setColorFilter(getColorCompat(R.color.shrana_heart));
            else favToggle.clearColorFilter();
            adapter.update(getFilteredRecipes());
        });

        filterBtn.setOnClickListener(v -> showFilterDialog(adapter));

        contentFrame.addView(root);
    }

    private ArrayList<Recipe> getFilteredRecipes() {
        shownRecipes.clear();
        String q = currentSearchQuery.toLowerCase(Locale.ROOT).trim();
        for (Recipe r : recipes) {
            boolean matchesSearch = r.title.toLowerCase(Locale.ROOT).contains(q) || r.description.toLowerCase(Locale.ROOT).contains(q);
            boolean matchesFav = !isFavoritesToggleOn || r.favorite;
            if (matchesSearch && matchesFav) shownRecipes.add(r);
        }
        return new ArrayList<>(shownRecipes);
    }

    private void showFilterDialog(RecipeAdapter adapter) {
        AlertDialog.Builder b = new AlertDialog.Builder(this);
        b.setTitle("Filtriranje");
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(20), dp(10), dp(20), dp(10));

        TextView tLabel = paragraph("Najdaljši skupni čas (min):");
        l.addView(tLabel);
        EditText tIn = input("Npr. 60");
        tIn.setInputType(InputType.TYPE_CLASS_NUMBER);
        l.addView(tIn);

        TextView cLabel = paragraph("Največ kalorij:");
        l.addView(cLabel);
        EditText calIn = input("Npr. 500");
        calIn.setInputType(InputType.TYPE_CLASS_NUMBER);
        l.addView(calIn);

        l.addView(sectionTitle("Obrok"));
        Spinner mSpin = new Spinner(this);
        String[] opts = {"Vsi", "Zajtrk", "Kosilo", "Večerja"};
        mSpin.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, opts));
        l.addView(mSpin);

        l.addView(sectionTitle("Oznake"));
        Set<String> allTags = getAllTags();
        LinearLayout tagsLayout = new LinearLayout(this);
        tagsLayout.setOrientation(LinearLayout.VERTICAL);
        Map<String, CheckBox> tagCheckBoxes = new HashMap<>();
        for (String tag : allTags) {
            CheckBox cb = new CheckBox(this);
            cb.setText(tag);
            cb.setTextColor(getColorCompat(R.color.shrana_text));
            tagsLayout.addView(cb);
            tagCheckBoxes.put(tag, cb);
        }
        ScrollView tagsScroll = new ScrollView(this);
        tagsScroll.addView(tagsLayout);
        l.addView(tagsScroll, new LinearLayout.LayoutParams(-1, dp(120)));

        b.setView(l);
        b.setPositiveButton("Uporabi", (d, w) -> {
            int limitT = getInt(tIn, 99999);
            int limitC = getInt(calIn, 99999);
            String selM = mSpin.getSelectedItem().toString();
            List<String> selectedTags = new ArrayList<>();
            for (Map.Entry<String, CheckBox> entry : tagCheckBoxes.entrySet()) {
                if (entry.getValue().isChecked()) selectedTags.add(entry.getKey());
            }
            
            ArrayList<Recipe> res = new ArrayList<>();
            for (Recipe r : recipes) {
                boolean timeOk = r.totalTime() <= limitT;
                boolean calOk = r.calories <= limitC;
                boolean mealOk = "Vsi".equals(selM) || selM.equalsIgnoreCase(r.mealType);
                boolean tagsOk = selectedTags.isEmpty();
                if (!selectedTags.isEmpty()) {
                    for (String t : selectedTags) {
                        if (r.tags.contains(t)) { tagsOk = true; break; }
                    }
                }
                if (timeOk && calOk && mealOk && tagsOk) res.add(r);
            }
            adapter.update(res);
        });
        b.setNegativeButton("Počisti", (d, w) -> adapter.update(getFilteredRecipes()));
        b.show();
    }

    private Set<String> getAllTags() {
        Set<String> tags = new HashSet<>();
        for (Recipe r : recipes) tags.addAll(r.tags);
        return tags;
    }

    private void showRecipeDetail(Recipe recipe) {
        markTab(tabRecipes);
        contentFrame.removeAllViews();
        ScrollView sv = new ScrollView(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(14), dp(18), dp(24));
        sv.addView(root);

        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        ImageButton back = iconButton(R.drawable.ic_arrow_back_24, "Nazaj");
        ImageButton edit = iconButton(R.drawable.ic_tune_24, "Uredi");
        ImageButton heart = iconButton(recipe.favorite ? R.drawable.ic_favorite_24 : R.drawable.ic_favorite_border_24, "Fav");
        if (recipe.favorite) heart.setColorFilter(getColorCompat(R.color.shrana_heart));
        
        top.addView(back, new LinearLayout.LayoutParams(dp(52), dp(44)));
        TextView sp = new TextView(this);
        top.addView(sp, new LinearLayout.LayoutParams(0, 1, 1));
        top.addView(edit, new LinearLayout.LayoutParams(dp(52), dp(44)));
        top.addView(heart, new LinearLayout.LayoutParams(dp(52), dp(44)));
        root.addView(top);

        ImageView iv = new ImageView(this);
        if (recipe.imageUri != null && !recipe.imageUri.isEmpty()) {
            try { iv.setImageURI(Uri.parse(recipe.imageUri)); } catch (Exception e) { iv.setBackgroundResource(R.drawable.bg_image_placeholder); }
        } else iv.setBackgroundResource(R.drawable.bg_image_placeholder);
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        root.addView(iv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(200)));

        TextView t = titleView(recipe.title);
        t.setPadding(0, dp(18), 0, dp(4));
        root.addView(t);
        
        if (recipe.mealType != null) {
            TextView mt = paragraph(recipe.mealType.toUpperCase());
            mt.setTypeface(Typeface.DEFAULT_BOLD);
            root.addView(mt);
        }
        
        if (!recipe.tags.isEmpty()) {
            TextView tagsView = paragraph("Oznake: " + String.join(", ", recipe.tags));
            tagsView.setTextSize(14);
            tagsView.setTextColor(Color.GRAY);
            root.addView(tagsView);
        }

        root.addView(paragraph(recipe.description));

        LinearLayout stats = new LinearLayout(this);
        stats.setPadding(0, dp(8), 0, dp(8));
        stats.addView(createStat(R.drawable.ic_timer_24, recipe.totalTime() + " min"));
        stats.addView(createStat(0, "🔥 " + recipe.calories + " kcal"));
        root.addView(stats);

        root.addView(sectionTitle("Sestavine"));
        for (Ingredient i : recipe.ingredients) root.addView(paragraph("• " + i.name + ": " + i.amount + " " + i.unit));
        root.addView(sectionTitle("Priprava"));
        root.addView(paragraph(recipe.steps));

        back.setOnClickListener(v -> showRecipes());
        edit.setOnClickListener(v -> showAddOrEditRecipe(recipe));
        heart.setOnClickListener(v -> {
            recipe.favorite = !recipe.favorite;
            heart.setImageResource(recipe.favorite ? R.drawable.ic_favorite_24 : R.drawable.ic_favorite_border_24);
            if (recipe.favorite) heart.setColorFilter(getColorCompat(R.color.shrana_heart));
            else heart.clearColorFilter();
            saveRecipes();
        });
        contentFrame.addView(sv);
    }

    private View createStat(int resId, String txt) {
        LinearLayout l = new LinearLayout(this);
        l.setGravity(Gravity.CENTER_VERTICAL);
        l.setPadding(0, 0, dp(16), 0);
        if (resId != 0) {
            ImageView i = new ImageView(this); i.setImageResource(resId);
            l.addView(i, new LinearLayout.LayoutParams(dp(18), dp(18)));
        }
        TextView t = paragraph(txt); t.setPadding(dp(4), 0, 0, 0);
        l.addView(t);
        return l;
    }

    private void showAddOrEditRecipe(@Nullable Recipe editing) {
        markTab(tabRecipes);
        contentFrame.removeAllViews();
        currentSelectedImageUri = editing != null ? editing.imageUri : null;
        ScrollView sv = new ScrollView(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(14), dp(18), dp(24));
        sv.addView(root);

        root.addView(titleView(editing == null ? "Dodaj nov recept" : "Uredi recept"));

        currentImagePreview = new ImageView(this);
        currentImagePreview.setBackgroundResource(R.drawable.bg_image_placeholder);
        if (currentSelectedImageUri != null) {
            try {
                currentImagePreview.setImageURI(Uri.parse(currentSelectedImageUri));
                currentImagePreview.setScaleType(ImageView.ScaleType.CENTER_CROP);
            } catch (Exception ignored) {}
        }
        currentImagePreview.setOnClickListener(v -> imagePickerLauncher.launch("image/*"));
        root.addView(currentImagePreview, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(150)));

        EditText tIn = input("Ime recepta");
        if (editing != null) tIn.setText(editing.title);
        root.addView(tIn);

        root.addView(sectionTitle("Čas priprave"));
        LinearLayout prepTimes = new LinearLayout(this);
        EditText pH = input("Ure"); pH.setInputType(InputType.TYPE_CLASS_NUMBER);
        EditText pM = input("Min"); pM.setInputType(InputType.TYPE_CLASS_NUMBER);
        if (editing != null) { pH.setText(String.valueOf(editing.prepTime / 60)); pM.setText(String.valueOf(editing.prepTime % 60)); }
        prepTimes.addView(pH, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        prepTimes.addView(pM, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        root.addView(prepTimes);

        root.addView(sectionTitle("Čas kuhanja"));
        LinearLayout cookTimes = new LinearLayout(this);
        EditText cH = input("Ure"); cH.setInputType(InputType.TYPE_CLASS_NUMBER);
        EditText cM = input("Min"); cM.setInputType(InputType.TYPE_CLASS_NUMBER);
        if (editing != null) { cH.setText(String.valueOf(editing.cookTime / 60)); cM.setText(String.valueOf(editing.cookTime % 60)); }
        cookTimes.addView(cH, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        cookTimes.addView(cM, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        root.addView(cookTimes);

        EditText cal = input("Kalorije"); cal.setInputType(InputType.TYPE_CLASS_NUMBER);
        if (editing != null) cal.setText(String.valueOf(editing.calories));
        root.addView(cal);

        EditText dIn = multiInput("Kratek opis");
        if (editing != null) dIn.setText(editing.description);
        root.addView(dIn);

        root.addView(sectionTitle("Obrok"));
        Spinner mSpin = new Spinner(this);
        String[] opts = {"Brez", "Zajtrk", "Kosilo", "Večerja"};
        mSpin.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, opts));
        if (editing != null && editing.mealType != null) {
            for (int i=0; i<opts.length; i++) if (opts[i].equalsIgnoreCase(editing.mealType)) mSpin.setSelection(i);
        }
        root.addView(mSpin);

        root.addView(sectionTitle("Oznake"));
        Set<String> allTags = getAllTags();
        List<String> selectedTags = new ArrayList<>();
        if (editing != null) selectedTags.addAll(editing.tags);
        
        LinearLayout existingTagsLayout = new LinearLayout(this);
        existingTagsLayout.setOrientation(LinearLayout.VERTICAL);
        for (String tag : allTags) {
            CheckBox cb = new CheckBox(this);
            cb.setText(tag);
            cb.setTextColor(getColorCompat(R.color.shrana_text));
            cb.setChecked(selectedTags.contains(tag));
            cb.setOnCheckedChangeListener((bv, isChecked) -> {
                if (isChecked) { if (!selectedTags.contains(tag)) selectedTags.add(tag); }
                else selectedTags.remove(tag);
            });
            existingTagsLayout.addView(cb);
        }
        root.addView(existingTagsLayout);

        EditText newTagIn = input("Dodaj nove oznake (loči z vejico)");
        root.addView(newTagIn);

        root.addView(sectionTitle("Sestavine"));
        LinearLayout ingContainer = new LinearLayout(this);
        ingContainer.setOrientation(LinearLayout.VERTICAL);
        root.addView(ingContainer);
        Button addIng = smallButton("+ Nova sestavina");
        addIng.setOnClickListener(v -> addIngRow(ingContainer, null));
        root.addView(addIng);
        if (editing != null) for (Ingredient i : editing.ingredients) addIngRow(ingContainer, i);
        else addIngRow(ingContainer, null);

        root.addView(sectionTitle("Postopek priprave"));
        EditText sIn = multiInput("Vpišite korake...");
        if (editing != null) sIn.setText(editing.steps);
        root.addView(sIn);

        LinearLayout btns = new LinearLayout(this);
        Button cancel = smallButton("Prekliči");
        Button save = yellowButton("Shrani", R.drawable.ic_add_black_24);
        btns.addView(cancel, new LinearLayout.LayoutParams(0, dp(50), 1));
        btns.addView(save, new LinearLayout.LayoutParams(0, dp(50), 1));
        root.addView(btns);

        cancel.setOnClickListener(v -> confirmCancel());
        save.setOnClickListener(v -> {
            String title = tIn.getText().toString().trim();
            if (title.isEmpty()) { tIn.setError("Vpiši ime"); return; }
            Recipe r = editing != null ? editing : new Recipe();
            r.title = title;
            r.description = dIn.getText().toString().trim();
            r.prepTime = getInt(pH, 0) * 60 + getInt(pM, 0);
            r.cookTime = getInt(cH, 0) * 60 + getInt(cM, 0);
            r.calories = getInt(cal, 0);
            r.steps = sIn.getText().toString().trim();
            r.imageUri = currentSelectedImageUri;
            r.mealType = mSpin.getSelectedItemPosition() == 0 ? null : mSpin.getSelectedItem().toString();
            
            r.tags.clear();
            r.tags.addAll(selectedTags);
            String newTagsTxt = newTagIn.getText().toString().trim();
            if (!newTagsTxt.isEmpty()) {
                String[] parts = newTagsTxt.split(",");
                for (String p : parts) {
                    String clean = p.trim();
                    if (!clean.isEmpty() && !r.tags.contains(clean)) r.tags.add(clean);
                }
            }

            r.ingredients.clear();
            for (int i=0; i<ingContainer.getChildCount(); i++) {
                LinearLayout row = (LinearLayout) ingContainer.getChildAt(i);
                String n = ((EditText)row.getChildAt(0)).getText().toString().trim();
                String a = ((EditText)row.getChildAt(1)).getText().toString().trim();
                String u = ((Spinner)row.getChildAt(2)).getSelectedItem().toString();
                if (!n.isEmpty()) r.ingredients.add(new Ingredient(n, a, u));
            }
            if (editing == null) recipes.add(r);
            saveRecipes(); showRecipes();
        });
        contentFrame.addView(sv);
    }

    private void addIngRow(LinearLayout c, @Nullable Ingredient ing) {
        LinearLayout r = new LinearLayout(this); r.setGravity(Gravity.CENTER_VERTICAL);
        EditText n = input("Ime"); if (ing != null) n.setText(ing.name);
        EditText a = input("Kol."); a.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        if (ing != null) a.setText(ing.amount);
        Spinner u = new Spinner(this);
        String[] units = {"g", "kg", "ml", "l", "tbst", "tsp", "kos"};
        u.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, units));
        if (ing != null) for (int i=0; i<units.length; i++) if (units[i].equals(ing.unit)) u.setSelection(i);
        r.addView(n, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 2f));
        r.addView(a, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        r.addView(u, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.2f));
        ImageButton d = new ImageButton(this); d.setImageResource(R.drawable.ic_close_24); d.setBackgroundResource(0);
        d.setOnClickListener(v -> c.removeView(r));
        r.addView(d, new LinearLayout.LayoutParams(dp(40), dp(40)));
        c.addView(r);
    }

    private void confirmCancel() {
        new AlertDialog.Builder(this).setTitle("Prekliči?").setMessage("Vsi vneseni podatki bodo izgubljeni.")
                .setNegativeButton("Ne", null).setPositiveButton("Da", (d, w) -> showRecipes()).show();
    }

    private class RecipeAdapter extends ArrayAdapter<Recipe> {
        RecipeAdapter(Context c, List<Recipe> l) { super(c, 0, new ArrayList<>(l)); }
        void update(List<Recipe> nl) { clear(); addAll(nl); notifyDataSetChanged(); }
        @NonNull @Override public View getView(int p, @Nullable View v, @NonNull ViewGroup parent) {
            if (v == null) {
                LinearLayout l = new LinearLayout(getContext()); l.setPadding(dp(16), dp(12), dp(16), dp(12));
                l.setGravity(Gravity.CENTER_VERTICAL);
                ImageView img = new ImageView(getContext()); l.addView(img, new LinearLayout.LayoutParams(dp(85), dp(85)));
                LinearLayout c = new LinearLayout(getContext()); c.setOrientation(LinearLayout.VERTICAL);
                c.setPadding(dp(12), 0, 0, 0);
                TextView title = new TextView(getContext()); title.setTextSize(18); title.setTypeface(null, Typeface.BOLD);
                title.setTextColor(getColorCompat(R.color.shrana_text)); c.addView(title);
                LinearLayout st = new LinearLayout(getContext()); c.addView(st);
                TextView desc = new TextView(getContext()); desc.setTextSize(14); desc.setMaxLines(1);
                desc.setTextColor(getColorCompat(R.color.shrana_border)); c.addView(desc);
                l.addView(c, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
                ImageView h = new ImageView(getContext()); l.addView(h, new LinearLayout.LayoutParams(dp(22), dp(22)));
                v = l;
            }
            Recipe r = getItem(p);
            ImageView i = (ImageView) ((LinearLayout)v).getChildAt(0);
            LinearLayout content = (LinearLayout) ((LinearLayout)v).getChildAt(1);
            TextView title = (TextView) content.getChildAt(0);
            LinearLayout stats = (LinearLayout) content.getChildAt(1);
            TextView d = (TextView) content.getChildAt(2);
            ImageView heart = (ImageView) ((LinearLayout)v).getChildAt(2);

            title.setText(r.title); d.setText(r.description);
            stats.removeAllViews(); stats.addView(createStat(R.drawable.ic_timer_24, r.totalTime() + "m"));
            stats.addView(createStat(0, "🔥 " + r.calories));
            if (r.imageUri != null && !r.imageUri.isEmpty()) {
                try { i.setImageURI(Uri.parse(r.imageUri)); } catch (Exception e) { i.setImageResource(R.drawable.bg_image_placeholder); }
            } else i.setImageResource(R.drawable.bg_image_placeholder);
            i.setScaleType(ImageView.ScaleType.CENTER_CROP);
            heart.setImageResource(r.favorite ? R.drawable.ic_favorite_24 : 0);
            if (r.favorite) heart.setColorFilter(getColorCompat(R.color.shrana_heart));
            return v;
        }
    }

    private void showShoppingList() {
        markTab(tabShopping); contentFrame.removeAllViews();
        LinearLayout root = createScreenRoot("Nakupovalni seznam");
        CheckBox all = new CheckBox(this); all.setText("Izberi vse"); all.setTextColor(getColorCompat(R.color.shrana_text)); all.setPadding(dp(16), 0, 0, 0);
        root.addView(all);
        ScrollView sv = new ScrollView(this); LinearLayout c = new LinearLayout(this); c.setOrientation(LinearLayout.VERTICAL);
        sv.addView(c); root.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        Button add = yellowButton("Dodaj", R.drawable.ic_add_black_24);
        add.setOnClickListener(v -> askForShoppingItem(c));
        root.addView(add); renderShoppingItems(c);
        all.setOnCheckedChangeListener((b, ch) -> { for (ShoppingItem i : shoppingItems) i.checked = ch; saveShoppingItems(); renderShoppingItems(c); });
        contentFrame.addView(root);
    }
    private void renderShoppingItems(LinearLayout c) {
        c.removeAllViews();
        for (ShoppingItem i : shoppingItems) {
            CheckBox cb = new CheckBox(this); cb.setText(i.name); cb.setChecked(i.checked); cb.setTextColor(getColorCompat(R.color.shrana_text));
            cb.setOnCheckedChangeListener((b, ch) -> { i.checked = ch; saveShoppingItems(); });
            c.addView(cb);
        }
    }
    private void askForShoppingItem(LinearLayout c) {
        EditText in = input("Npr. 500g kave");
        new AlertDialog.Builder(this).setTitle("Dodaj").setView(in).setPositiveButton("OK", (d, w) -> {
            if (!in.getText().toString().isEmpty()) { shoppingItems.add(new ShoppingItem(in.getText().toString(), false)); saveShoppingItems(); renderShoppingItems(c); }
        }).show();
    }
    private void showTimers() {
        markTab(tabTimers); contentFrame.removeAllViews();
        LinearLayout root = createScreenRoot("Časovniki");
        TextView tt = titleView("00:00"); tt.setTextSize(50); tt.setGravity(Gravity.CENTER); root.addView(tt);
        EditText m = input("Minute"); m.setInputType(InputType.TYPE_CLASS_NUMBER); root.addView(m);
        Button s = yellowButton("Začni", R.drawable.ic_timer_24);
        s.setOnClickListener(v -> {
            int mins = getInt(m, 0); if (mins <= 0) return;
            if (currentTimer != null) currentTimer.cancel();
            currentTimer = new CountDownTimer(mins * 60000L, 1000) {
                @Override public void onTick(long ms) { tt.setText(formatTime(ms)); }
                @Override public void onFinish() { tt.setText("00:00"); Toast.makeText(MainActivity.this, "Končano!", Toast.LENGTH_LONG).show(); }
            }.start();
        });
        root.addView(s); contentFrame.addView(root);
    }
    private void showAssistant() {
        markTab(tabAssistant); contentFrame.removeAllViews();
        LinearLayout root = createScreenRoot("Pomočnik");
        TextView conv = paragraph("Vprašaj me karkoli o kuhanju!"); root.addView(conv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        EditText q = input("Vprašanje..."); Button send = yellowButton("Pošlji", R.drawable.ic_send_24);
        send.setOnClickListener(v -> { String txt = q.getText().toString(); if (!txt.isEmpty()) { conv.setText(conv.getText() + "\n\nVi: " + txt + "\nShrana: Recept najdeš v zavihku recepti!"); q.setText(""); } });
        root.addView(q); root.addView(send); contentFrame.addView(root);
    }
    private void showCalendar() {
        markTab(tabCalendar); contentFrame.removeAllViews();
        LinearLayout root = createScreenRoot("Koledar");
        Calendar cal = Calendar.getInstance(); SimpleDateFormat f = new SimpleDateFormat("dd. MMM", new Locale("sl"));
        for (int i=0; i<7; i++) {
            TextView t = paragraph(f.format(cal.getTime())); t.setPadding(dp(16), dp(16), 0, 0); root.addView(t);
            cal.add(Calendar.DAY_OF_MONTH, 1);
        }
        contentFrame.addView(root);
    }

    private LinearLayout createScreenRoot(String title) {
        LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL);
        l.setBackgroundColor(getColorCompat(R.color.shrana_background));
        TextView tv = titleView(title); tv.setPadding(dp(16), dp(16), dp(16), dp(8)); l.addView(tv);
        return l;
    }
    private TextView titleView(String s) { TextView t = new TextView(this); t.setText(s); t.setTextSize(28); t.setTypeface(null, Typeface.BOLD); t.setTextColor(getColorCompat(R.color.shrana_text)); return t; }
    private TextView sectionTitle(String s) { TextView t = new TextView(this); t.setText(s); t.setTextSize(20); t.setTypeface(null, Typeface.BOLD); t.setPadding(0, dp(18), 0, dp(6)); t.setTextColor(getColorCompat(R.color.shrana_text)); return t; }
    private TextView paragraph(String s) { TextView t = new TextView(this); t.setText(s); t.setTextSize(16); t.setTextColor(getColorCompat(R.color.shrana_text)); return t; }
    private EditText input(String h) { EditText e = new EditText(this); e.setHint(h); e.setBackgroundResource(R.drawable.bg_input); e.setPadding(dp(12), 0, dp(12), 0); e.setTextColor(getColorCompat(R.color.shrana_text)); e.setHintTextColor(getColorCompat(R.color.shrana_border)); e.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(52))); return e; }
    private EditText multiInput(String h) { EditText e = input(h); e.setSingleLine(false); e.setMinLines(3); e.setGravity(Gravity.TOP); e.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(110))); return e; }
    private Button yellowButton(String s, int icon) { Button b = new Button(this); b.setText(s); b.setBackgroundResource(R.drawable.bg_button_yellow); b.setAllCaps(false); if (icon != 0) b.setCompoundDrawablesWithIntrinsicBounds(icon, 0, 0, 0); b.setCompoundDrawablePadding(dp(6)); return b; }
    private ImageButton iconButton(int i, String d) { ImageButton b = new ImageButton(this); b.setImageResource(i); b.setContentDescription(d); b.setBackgroundResource(R.drawable.bg_button_light); b.setPadding(dp(10), dp(10), dp(10), dp(10)); return b; }
    private Button smallButton(String s) { Button b = new Button(this); b.setText(s); b.setAllCaps(false); b.setBackgroundResource(R.drawable.bg_button_light); b.setTextColor(getColorCompat(R.color.shrana_text)); return b; }
    private void markTab(Button s) { Button[] ts = {tabCalendar, tabShopping, tabRecipes, tabTimers, tabAssistant}; for (Button t : ts) { boolean sel = t == s; t.setBackgroundResource(sel ? R.drawable.bg_tab_selected : R.drawable.bg_tab_normal); t.setTextColor(getColorCompat(sel ? R.color.black : R.color.shrana_text)); } }
    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density + 0.5f); }
    private int getColorCompat(int id) { return getResources().getColor(id, getTheme()); }
    private int getInt(EditText in, int def) { try { return Integer.parseInt(in.getText().toString().trim()); } catch (Exception e) { return def; } }
    private String formatTime(long ms) { long s = ms / 1000; return String.format(Locale.ROOT, "%02d:%02d", s / 60, s % 60); }

    private void loadRecipes() {
        recipes.clear(); try {
            JSONArray a = new JSONArray(prefs.getString(KEY_RECEPTI, "[]"));
            for (int i=0; i<a.length(); i++) recipes.add(Recipe.fromJson(a.getJSONObject(i)));
        } catch (Exception ignored) {}
    }
    private void saveRecipes() {
        JSONArray a = new JSONArray(); for (Recipe r : recipes) a.put(r.toJson());
        prefs.edit().putString(KEY_RECEPTI, a.toString()).apply();
    }
    private void loadShoppingItems() {
        shoppingItems.clear(); try {
            JSONArray a = new JSONArray(prefs.getString(KEY_SEZNAM, "[]"));
            for (int i=0; i<a.length(); i++) shoppingItems.add(new ShoppingItem(a.getJSONObject(i).getString("name"), a.getJSONObject(i).getBoolean("checked")));
        } catch (Exception ignored) {}
    }
    private void saveShoppingItems() {
        JSONArray a = new JSONArray(); for (ShoppingItem i : shoppingItems) { try { JSONObject o = new JSONObject(); o.put("name", i.name); o.put("checked", i.checked); a.put(o); } catch (Exception ignored) {} }
        prefs.edit().putString(KEY_SEZNAM, a.toString()).apply();
    }
    private void loadMealPlan() {
        mealPlan.clear(); try {
            JSONObject o = new JSONObject(prefs.getString(KEY_KOLEDAR, "{}")); JSONArray n = o.names();
            if (n != null) for (int i=0; i<n.length(); i++) mealPlan.put(n.getString(i), o.getString(n.getString(i)));
        } catch (Exception ignored) {}
    }
    private void saveMealPlan() {
        JSONObject o = new JSONObject(); try { for (String k : mealPlan.keySet()) o.put(k, mealPlan.get(k)); } catch (Exception ignored) {}
        prefs.edit().putString(KEY_KOLEDAR, o.toString()).apply();
    }

    private static class Recipe {
        String id = UUID.randomUUID().toString(), title = "", description = "", steps = "", imageUri, mealType, comment = "";
        int prepTime = 0, cookTime = 0, calories = 0; boolean favorite = false;
        ArrayList<Ingredient> ingredients = new ArrayList<>();
        ArrayList<String> tags = new ArrayList<>();
        int totalTime() { return prepTime + cookTime; }
        JSONObject toJson() {
            JSONObject o = new JSONObject(); try {
                o.put("id", id); o.put("title", title); o.put("description", description); o.put("prepTime", prepTime); o.put("cookTime", cookTime);
                o.put("calories", calories); o.put("steps", steps); o.put("favorite", favorite); o.put("comment", comment);
                o.put("imageUri", imageUri); o.put("mealType", mealType);
                JSONArray ia = new JSONArray(); for (Ingredient i : ingredients) ia.put(i.toJson()); o.put("ingredients", ia);
                JSONArray ta = new JSONArray(); for (String t : tags) ta.put(t); o.put("tags", ta);
            } catch (Exception ignored) {} return o;
        }
        static Recipe fromJson(JSONObject o) {
            Recipe r = new Recipe(); r.id = o.optString("id"); r.title = o.optString("title"); r.description = o.optString("description");
            r.prepTime = o.optInt("prepTime"); r.cookTime = o.optInt("cookTime"); r.calories = o.optInt("calories"); 
            r.steps = o.optString("steps"); r.comment = o.optString("comment", "");
            r.favorite = o.optBoolean("favorite"); r.imageUri = o.optString("imageUri", null); r.mealType = o.optString("mealType", null);
            JSONArray ia = o.optJSONArray("ingredients"); if (ia != null) for (int i=0; i<ia.length(); i++) r.ingredients.add(Ingredient.fromJson(ia.optJSONObject(i)));
            JSONArray ta = o.optJSONArray("tags"); if (ta != null) for (int i=0; i<ta.length(); i++) r.tags.add(ta.optString(i));
            return r;
        }
    }
    private static class Ingredient {
        String name, amount, unit; Ingredient(String n, String a, String u) { name = n; amount = a; unit = u; }
        JSONObject toJson() { JSONObject o = new JSONObject(); try { o.put("name", name); o.put("amount", amount); o.put("unit", unit); } catch (Exception ignored) {} return o; }
        static Ingredient fromJson(JSONObject o) { return new Ingredient(o.optString("name"), o.optString("amount"), o.optString("unit")); }
    }
    private static class ShoppingItem { String name; boolean checked; ShoppingItem(String n, boolean c) { name = n; checked = c; } }
}
