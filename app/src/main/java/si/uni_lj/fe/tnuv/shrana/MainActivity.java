package si.uni_lj.fe.tnuv.shrana;

import android.app.AlertDialog;
import android.app.TimePickerDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.text.Editable;
import android.text.InputType;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextWatcher;
import android.text.style.StyleSpan;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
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
import android.widget.AdapterView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;
import android.os.Looper;
import android.os.SystemClock;

import androidx.activity.EdgeToEdge;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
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
    private static final String KEY_TIMERS = "casovniki";

    private static final int COLOR_RECIPE_BROWN = 0xFF8D6E63;
    private static final int COLOR_FIRE_ICON = 0xFFE65100;
    private static final int COLOR_TIMER_ICON = 0xFFFBC02D;
    private static final int COLOR_TIMER_DELETE = 0xFFE53935;
    private static final int COLOR_TIMER_RESUME = 0xFF2E7D32;

    private FrameLayout contentFrame;
    private Button tabCalendar, tabShopping, tabRecipes, tabTimers, tabAssistant;

    private final ArrayList<Recipe> recipes = new ArrayList<>();
    private final ArrayList<Recipe> shownRecipes = new ArrayList<>();
    private final ArrayList<ShoppingItem> shoppingItems = new ArrayList<>();
    private final ArrayList<TimerItem> timers = new ArrayList<>();
    private final Map<String, String> mealPlan = new HashMap<>();

    private SharedPreferences prefs;
    private final Handler timerUiHandler = new Handler(Looper.getMainLooper());
    private final Map<String, TimerViews> timerViewsById = new HashMap<>();
    private FrameLayout timersContentArea;
    private final Runnable timerUiRefresh = new Runnable() {
        @Override
        public void run() {
            if (currentScreen != Screen.TIMERS || timersContentArea == null) {
                return;
            }

            ArrayList<String> finishedTimers = syncTimersToNow();
            if (!finishedTimers.isEmpty()) {
                renderTimersContent();
                showFinishedTimersToast(finishedTimers);
            } else {
                updateVisibleTimers();
            }

            timerUiHandler.postDelayed(this, 1000);
        }
    };

    private boolean isFavoritesToggleOn = false;
    private String currentSearchQuery = "";
    private boolean recipeSelectionMode = false;
    private boolean recipeFormDirty = false;
    private enum Screen {
        RECIPES,
        RECIPE_DETAIL,
        ADD_RECIPE,
        EDIT_RECIPE,
        SHOPPING,
        TIMERS,
        ASSISTANT,
        CALENDAR
    }

    private Screen currentScreen = Screen.RECIPES;
    private Recipe currentRecipeForBack = null;
    private ActivityResultLauncher<String[]> imagePickerLauncher;
    private ImageView currentImagePreview;
    private String currentSelectedImageUri;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO);

        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_main);

        getWindow().setStatusBarColor(getColorCompat(R.color.shrana_background));
        getWindow().setNavigationBarColor(getColorCompat(R.color.shrana_background));

        View decor = getWindow().getDecorView();
        decor.setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR |
                        View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        );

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

        imagePickerLauncher = registerForActivityResult(new ActivityResultContracts.OpenDocument(), uri -> {
            if (uri != null) {
                try {
                    final int takeFlags = Intent.FLAG_GRANT_READ_URI_PERMISSION;
                    getContentResolver().takePersistableUriPermission(uri, takeFlags);

                    currentSelectedImageUri = uri.toString();
                    markRecipeFormDirty();

                    if (currentImagePreview != null) {
                        currentImagePreview.setImageURI(uri);
                        currentImagePreview.setScaleType(ImageView.ScaleType.CENTER_CROP);
                    }
                } catch (SecurityException e) {
                    currentSelectedImageUri = null;

                    if (currentImagePreview != null) {
                        currentImagePreview.setImageResource(R.drawable.bg_image_placeholder);
                    }

                    Toast.makeText(this, "Slike ni bilo mogoče trajno shraniti.", Toast.LENGTH_SHORT).show();
                }
            }
        });

        loadRecipes();
        loadShoppingItems();
        loadMealPlan();
        loadTimers();

        tabCalendar.setOnClickListener(v -> showCalendar());
        tabShopping.setOnClickListener(v -> showShoppingList());
        tabRecipes.setOnClickListener(v -> showRecipes());
        tabTimers.setOnClickListener(v -> showTimers());
        tabAssistant.setOnClickListener(v -> showAssistant());

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                handleAppBack();
            }
        });

        showRecipes();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        timerUiHandler.removeCallbacksAndMessages(null);
    }

    private void handleAppBack() {
        if (recipeSelectionMode) {
            clearRecipeSelection();
            showRecipes();
            return;
        }

        if (currentScreen == Screen.ADD_RECIPE) {
            confirmDiscardRecipeChanges(() -> showRecipes());
            return;
        }

        if (currentScreen == Screen.EDIT_RECIPE) {
            confirmDiscardRecipeChanges(() -> {
                if (currentRecipeForBack != null && recipes.contains(currentRecipeForBack)) {
                    showRecipeDetail(currentRecipeForBack);
                } else {
                    showRecipes();
                }
            });
            return;
        }

        if (currentScreen == Screen.RECIPE_DETAIL) {
            showRecipes();
            return;
        }

        if (currentScreen != Screen.RECIPES) {
            showRecipes();
            return;
        }

        finish();
    }

    private void showRecipes() {
        currentScreen = Screen.RECIPES;
        currentRecipeForBack = null;
        setKeepScreenOn(false);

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

        ImageButton filterBtn = iconButton(R.drawable.ic_filter_list_24, "Filtri");
        searchRow.addView(filterBtn, new LinearLayout.LayoutParams(dp(52), dp(48)));

        ImageButton favToggle = iconButton(isFavoritesToggleOn ? R.drawable.ic_favorite_24 : R.drawable.ic_favorite_border_24, "Priljubljeni");
        if (isFavoritesToggleOn) favToggle.setColorFilter(getColorCompat(R.color.shrana_heart));
        searchRow.addView(favToggle, new LinearLayout.LayoutParams(dp(52), dp(48)));
        root.addView(searchRow);

        ListView list = new ListView(this);
        list.setDivider(null);
        RecipeAdapter adapter = new RecipeAdapter(this, getFilteredRecipes());
        list.setAdapter(adapter);

        list.setOnItemClickListener((p, v, pos, id) -> {
            Recipe clicked = adapter.getItem(pos);
            if (clicked == null) return;

            if (recipeSelectionMode) {
                clicked.selected = !clicked.selected;

                if (!hasSelectedRecipes()) {
                    recipeSelectionMode = false;
                }

                adapter.update(getFilteredRecipes());
            } else {
                showRecipeDetail(clicked);
            }
        });

        list.setOnItemLongClickListener((p, v, pos, id) -> {
            Recipe clicked = adapter.getItem(pos);
            if (clicked == null) return true;

            recipeSelectionMode = true;

            for (Recipe r : recipes) {
                r.selected = false;
            }

            clicked.selected = true;

            showRecipes();

            return true;
        });

        root.addView(list, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        LinearLayout bottom = new LinearLayout(this);
        bottom.setOrientation(LinearLayout.HORIZONTAL);
        bottom.setGravity(Gravity.CENTER_VERTICAL);
        bottom.setPadding(dp(16), dp(8), dp(16), dp(8));

        Button deleteSelected = smallButton("Izbriši izbrano");
        deleteSelected.setVisibility(recipeSelectionMode ? View.VISIBLE : View.GONE);

        deleteSelected.setOnClickListener(v -> {
            new AlertDialog.Builder(this)
                    .setTitle("Izbriši izbrano?")
                    .setMessage("Ali ste prepričani, da želite izbrisati izbrane recepte?")
                    .setNegativeButton("Ne", null)
                    .setPositiveButton("Da", (dialog, which) -> {
                        ArrayList<Recipe> toRemove = new ArrayList<>();
                        for (Recipe r : recipes) {
                            if (r.selected) toRemove.add(r);
                        }

                        recipes.removeAll(toRemove);
                        clearRecipeSelection();
                        saveRecipes();
                        showRecipes();
                    })
                    .show();
        });

        bottom.addView(deleteSelected, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                dp(48)
        ));

        TextView flexibleSpacer = new TextView(this);
        bottom.addView(flexibleSpacer, new LinearLayout.LayoutParams(
                0,
                1,
                1
        ));

        Button add = yellowButton("Dodaj", R.drawable.ic_add_black_24);
        add.setOnClickListener(v -> showAddOrEditRecipe(null));
        bottom.addView(add, new LinearLayout.LayoutParams(dp(130), dp(48)));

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

        String q = currentSearchQuery == null ? "" : currentSearchQuery.toLowerCase(Locale.ROOT).trim();

        for (Recipe r : recipes) {
            String title = r.title == null ? "" : r.title;
            String description = r.description == null ? "" : r.description;

            boolean matchesSearch =
                    title.toLowerCase(Locale.ROOT).contains(q) ||
                            description.toLowerCase(Locale.ROOT).contains(q);

            boolean matchesFav = !isFavoritesToggleOn || r.favorite;

            if (matchesSearch && matchesFav) {
                shownRecipes.add(r);
            }
        }

        return new ArrayList<>(shownRecipes);
    }

    private void markRecipeFormDirty() {
        if (currentScreen == Screen.ADD_RECIPE || currentScreen == Screen.EDIT_RECIPE) {
            recipeFormDirty = true;
        }
    }

    private void confirmDiscardRecipeChanges(Runnable continueAction) {
        if (!recipeFormDirty) {
            continueAction.run();
            return;
        }

        new AlertDialog.Builder(this)
                .setTitle("Zavrzi spremembe?")
                .setMessage("Vneseni podatki ne bodo shranjeni. Ali želite nadaljevati?")
                .setNegativeButton("Ostani", null)
                .setPositiveButton("Zavrzi", (dialog, which) -> {
                    recipeFormDirty = false;
                    continueAction.run();
                })
                .show();
    }

    private void addDirtyWatcher(EditText editText) {
        editText.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                markRecipeFormDirty();
            }

            @Override
            public void afterTextChanged(Editable s) {}
        });
    }

    private void addDirtySpinnerWatcher(Spinner spinner) {
        spinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            private boolean firstCall = true;

            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (firstCall) {
                    firstCall = false;
                    return;
                }

                markRecipeFormDirty();
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });
    }

    private boolean hasSelectedRecipes() {
        for (Recipe r : recipes) {
            if (r.selected) return true;
        }
        return false;
    }

    private void clearRecipeSelection() {
        for (Recipe r : recipes) {
            r.selected = false;
        }
        recipeSelectionMode = false;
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
                        if (r.tags != null && r.tags.contains(t)) {
                            tagsOk = true;
                            break;
                        }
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

        for (Recipe r : recipes) {
            if (r.tags == null) continue;

            for (String tag : r.tags) {
                if (tag == null) continue;

                String clean = tag.trim();
                if (!clean.isEmpty() && !clean.equals("null")) {
                    tags.add(clean);
                }
            }
        }

        return tags;
    }

    private void showRecipeDetail(Recipe recipe) {
        currentScreen = Screen.RECIPE_DETAIL;
        currentRecipeForBack = recipe;
        setKeepScreenOn(true);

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
        ImageButton edit = iconButton(R.drawable.edit_24px, "Uredi");
        ImageButton heart = iconButton(recipe.favorite ? R.drawable.ic_favorite_24 : R.drawable.ic_favorite_border_24, "Fav");
        if (recipe.favorite) heart.setColorFilter(getColorCompat(R.color.shrana_heart));
        
        top.addView(back, new LinearLayout.LayoutParams(dp(52), dp(44)));
        TextView sp = new TextView(this);
        top.addView(sp, new LinearLayout.LayoutParams(0, 1, 1));
        top.addView(edit, new LinearLayout.LayoutParams(dp(52), dp(44)));
        top.addView(heart, new LinearLayout.LayoutParams(dp(52), dp(44)));
        root.addView(top);

        ImageView iv = new ImageView(this);
        loadRecipeImage(iv, recipe.imageUri);
        root.addView(iv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(200)));

        TextView t = titleView(recipe.title);
        t.setPadding(0, dp(18), 0, dp(4));
        root.addView(t);
        
        root.addView(paragraph(recipe.description != null ? recipe.description : ""));

        LinearLayout stats = new LinearLayout(this);
        stats.setPadding(0, dp(8), 0, dp(8));
        stats.addView(createStat(R.drawable.ic_timer_24, formatRecipeDurationStyled(recipe.totalTime()), COLOR_TIMER_ICON));
        stats.addView(createStat(R.drawable.local_fire_department_24px, formatCaloriesStat(recipe.calories), COLOR_FIRE_ICON));
        if (recipe.mealType != null) {
            String mealType = recipe.mealType.trim();
            if (!mealType.isEmpty() && !mealType.equals("null")) {
                int mealIcon = R.drawable.bakery_dining_24px;
                if (mealType.equalsIgnoreCase("Kosilo")) {
                    mealIcon = R.drawable.lunch_dining_24px;
                } else if (mealType.equalsIgnoreCase("Večerja")) {
                    mealIcon = R.drawable.dinner_dining_24px;
                }
                stats.addView(createStat(mealIcon, boldLowercaseText(mealType), COLOR_RECIPE_BROWN));
            }
        }
        root.addView(stats);

        if (recipe.tags != null && !recipe.tags.isEmpty()) {
            FlowLayout tagsContainer = new FlowLayout(this);
            tagsContainer.setPadding(0, dp(4), 0, dp(8));

            for (String tag : recipe.tags) {
                if (tag == null) continue;

                String clean = tag.trim();
                if (clean.isEmpty() || clean.equals("null")) continue;

                tagsContainer.addView(createTagChip(clean));
            }

            if (tagsContainer.getChildCount() > 0) {
                root.addView(tagsContainer);
            }
        }

        root.addView(sectionTitle("Sestavine"));

        if (recipe.ingredients != null && !recipe.ingredients.isEmpty()) {
            for (Ingredient i : recipe.ingredients) {
                if (i == null) continue;

                String name = i.name != null ? i.name : "";
                String amount = i.amount != null ? i.amount : "";
                String unit = i.unit != null ? i.unit : "";

                if (!name.trim().isEmpty()) {
                    root.addView(paragraph("• " + name + ": " + amount + " " + unit));
                }
            }
        } else {
            root.addView(paragraph("Ni vnesenih sestavin."));
        }

        root.addView(sectionTitle("Priprava"));
        root.addView(paragraph(recipe.steps != null ? recipe.steps : ""));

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

    private String joinTags(ArrayList<String> tags) {
        if (tags == null || tags.isEmpty()) {
            return "";
        }

        StringBuilder sb = new StringBuilder();

        for (String tag : tags) {
            if (tag == null) continue;

            String clean = tag.trim();
            if (clean.isEmpty() || clean.equals("null")) continue;

            if (sb.length() > 0) {
                sb.append(", ");
            }

            sb.append(clean);
        }

        return sb.toString();
    }

    private View createStat(int resId, CharSequence txt) {
        return createStat(resId, txt, 0);
    }

    private View createStat(int resId, CharSequence txt, int tintColor) {
        LinearLayout l = new LinearLayout(this);
        l.setGravity(Gravity.CENTER_VERTICAL);
        l.setPadding(0, 0, dp(16), 0);
        if (resId != 0) {
            ImageView i = new ImageView(this); i.setImageResource(resId);
            if (tintColor != 0) i.setColorFilter(tintColor);
            l.addView(i, new LinearLayout.LayoutParams(dp(18), dp(18)));
        }
        TextView t = paragraph(txt); t.setPadding(dp(4), 0, 0, 0);
        l.addView(t);
        return l;
    }

    private CharSequence boldLowercaseText(String text) {
        String clean = text == null ? "" : text.trim().toLowerCase(Locale.ROOT);
        SpannableStringBuilder sb = new SpannableStringBuilder(clean);
        if (sb.length() > 0) {
            sb.setSpan(new StyleSpan(Typeface.BOLD), 0, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        return sb;
    }

    private View createTagChip(String tag) {
        LinearLayout chip = new LinearLayout(this);
        chip.setOrientation(LinearLayout.HORIZONTAL);
        chip.setGravity(Gravity.CENTER_VERTICAL);
        chip.setBackgroundResource(R.drawable.bg_button_light);
        chip.setPadding(dp(10), dp(7), dp(12), dp(7));

        ViewGroup.MarginLayoutParams chipParams = new ViewGroup.MarginLayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        chipParams.setMargins(0, 0, dp(8), dp(8));
        chip.setLayoutParams(chipParams);

        ImageView icon = new ImageView(this);
        icon.setImageResource(R.drawable.tag_24px);
        icon.setColorFilter(COLOR_RECIPE_BROWN);
        chip.addView(icon, new LinearLayout.LayoutParams(dp(16), dp(16)));

        TextView text = new TextView(this);
        text.setText(tag);
        text.setTypeface(null, Typeface.BOLD);
        text.setTextColor(getColorCompat(R.color.shrana_text));
        text.setPadding(dp(6), 0, 0, 0);
        chip.addView(text);

        return chip;
    }

    private void showAddOrEditRecipe(@Nullable Recipe editing) {
        setKeepScreenOn(false);

        if (editing == null) {
            currentScreen = Screen.ADD_RECIPE;
            currentRecipeForBack = null;
        } else {
            currentScreen = Screen.EDIT_RECIPE;
            currentRecipeForBack = editing;
        }

        recipeFormDirty = false;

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
        loadRecipeImage(currentImagePreview, currentSelectedImageUri);
        currentImagePreview.setOnClickListener(v -> imagePickerLauncher.launch(new String[]{"image/*"}));
        root.addView(currentImagePreview, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(150)));

        EditText tIn = input("Ime recepta");
        if (editing != null) tIn.setText(editing.title);
        root.addView(tIn);

        root.addView(sectionTitle("Čas priprave"));
        int[] selectedPrepMinutes = {editing != null ? Math.max(0, editing.prepTime) : 0};
        TextView prepTimeValue = paragraph("Priprava: " + formatMinutesAsHoursAndMinutes(selectedPrepMinutes[0]));
        prepTimeValue.setPadding(0, 0, 0, dp(8));
        root.addView(prepTimeValue);

        Button pickPrepTime = smallButton("Izberi čas priprave");
        pickPrepTime.setOnClickListener(v -> {
            int initialHour = selectedPrepMinutes[0] / 60;
            int initialMinute = selectedPrepMinutes[0] % 60;
            new TimePickerDialog(
                    this,
                    (view, hourOfDay, minute) -> {
                        selectedPrepMinutes[0] = (hourOfDay * 60) + minute;
                        prepTimeValue.setText("Priprava: " + formatMinutesAsHoursAndMinutes(selectedPrepMinutes[0]));
                        markRecipeFormDirty();
                    },
                    initialHour,
                    initialMinute,
                    true
            ).show();
        });
        root.addView(pickPrepTime);

        root.addView(sectionTitle("Čas kuhanja"));
        int[] selectedCookMinutes = {editing != null ? Math.max(0, editing.cookTime) : 0};
        TextView cookTimeValue = paragraph("Kuhanje: " + formatMinutesAsHoursAndMinutes(selectedCookMinutes[0]));
        cookTimeValue.setPadding(0, 0, 0, dp(8));
        root.addView(cookTimeValue);

        Button pickCookTime = smallButton("Izberi čas kuhanja");
        pickCookTime.setOnClickListener(v -> {
            int initialHour = selectedCookMinutes[0] / 60;
            int initialMinute = selectedCookMinutes[0] % 60;
            new TimePickerDialog(
                    this,
                    (view, hourOfDay, minute) -> {
                        selectedCookMinutes[0] = (hourOfDay * 60) + minute;
                        cookTimeValue.setText("Kuhanje: " + formatMinutesAsHoursAndMinutes(selectedCookMinutes[0]));
                        markRecipeFormDirty();
                    },
                    initialHour,
                    initialMinute,
                    true
            ).show();
        });
        root.addView(pickCookTime);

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
        if (editing != null && editing.tags != null) {
            selectedTags.addAll(editing.tags);
        }
        
        LinearLayout existingTagsLayout = new LinearLayout(this);
        existingTagsLayout.setOrientation(LinearLayout.VERTICAL);
        for (String tag : allTags) {
            CheckBox cb = new CheckBox(this);
            cb.setText(tag);
            cb.setTextColor(getColorCompat(R.color.shrana_text));
            cb.setChecked(selectedTags.contains(tag));
            cb.setOnCheckedChangeListener((bv, isChecked) -> {
                if (isChecked) {
                    if (!selectedTags.contains(tag)) selectedTags.add(tag);
                } else {
                    selectedTags.remove(tag);
                }

                markRecipeFormDirty();
            });
            existingTagsLayout.addView(cb);
        }
        root.addView(existingTagsLayout);

        EditText newTagIn = input("Dodaj oznako in pritisni Enter");
        newTagIn.setSingleLine(true);
        newTagIn.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
        newTagIn.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        newTagIn.setOnEditorActionListener((v, actionId, event) -> {
            boolean isEnter = event != null && event.getKeyCode() == android.view.KeyEvent.KEYCODE_ENTER && event.getAction() == android.view.KeyEvent.ACTION_DOWN;
            boolean isDone = actionId == android.view.inputmethod.EditorInfo.IME_ACTION_DONE;
            if (!isEnter && !isDone) {
                return false;
            }

            String clean = newTagIn.getText().toString().trim();
            if (!clean.isEmpty() && !selectedTags.contains(clean)) {
                selectedTags.add(clean);
                existingTagsLayout.addView(createTagChip(clean));
                markRecipeFormDirty();
            }

            newTagIn.setText("");
            return true;
        });
        root.addView(newTagIn);

        root.addView(sectionTitle("Sestavine"));
        LinearLayout ingContainer = new LinearLayout(this);
        ingContainer.setOrientation(LinearLayout.VERTICAL);
        root.addView(ingContainer);
        Button addIng = smallButton("+ Nova sestavina");
        addIng.setOnClickListener(v -> {
            addIngRow(ingContainer, null);
            markRecipeFormDirty();
        });
        root.addView(addIng);
        if (editing != null && editing.ingredients != null && !editing.ingredients.isEmpty()) {
            for (Ingredient i : editing.ingredients) {
                if (i != null) {
                    addIngRow(ingContainer, i);
                }
            }
        } else {
            addIngRow(ingContainer, null);
        }

        root.addView(sectionTitle("Postopek priprave"));
        EditText sIn = multiInput("Vpišite korake...");
        if (editing != null) sIn.setText(editing.steps);
        root.addView(sIn);

        // Watcherji za zaznavanje sprememb v obrazcu
        addDirtyWatcher(tIn);
        addDirtyWatcher(cal);
        addDirtyWatcher(dIn);
        addDirtyWatcher(newTagIn);
        addDirtyWatcher(sIn);
        addDirtySpinnerWatcher(mSpin);

        LinearLayout btns = new LinearLayout(this);
        Button cancel = smallButton("Prekliči");
        Button save = yellowButton("Shrani", R.drawable.save_24px);
        btns.addView(cancel, new LinearLayout.LayoutParams(0, dp(50), 1));
        btns.addView(save, new LinearLayout.LayoutParams(0, dp(50), 1));
        root.addView(btns);

        cancel.setOnClickListener(v -> {
            if (editing == null) {
                confirmDiscardRecipeChanges(() -> showRecipes());
            } else {
                confirmDiscardRecipeChanges(() -> showRecipeDetail(editing));
            }
        });

        save.setOnClickListener(v -> {
            String title = tIn.getText().toString().trim();
            if (title.isEmpty()) { tIn.setError("Vpiši ime"); return; }
            Recipe r = editing != null ? editing : new Recipe();
            r.title = title;
            r.description = dIn.getText().toString().trim();
            r.prepTime = selectedPrepMinutes[0];
            r.cookTime = selectedCookMinutes[0];
            r.calories = getInt(cal, 0);
            r.steps = sIn.getText().toString().trim();
            r.imageUri = currentSelectedImageUri;
            r.mealType = mSpin.getSelectedItemPosition() == 0 ? null : mSpin.getSelectedItem().toString();
            
            r.tags.clear();
            r.tags.addAll(selectedTags);

            r.ingredients.clear();
            for (int i=0; i<ingContainer.getChildCount(); i++) {
                LinearLayout row = (LinearLayout) ingContainer.getChildAt(i);
                String n = ((EditText)row.getChildAt(0)).getText().toString().trim();
                String a = ((EditText)row.getChildAt(1)).getText().toString().trim();
                String u = ((Spinner)row.getChildAt(2)).getSelectedItem().toString();
                if (!n.isEmpty()) r.ingredients.add(new Ingredient(n, a, u));
            }
            if (editing == null) recipes.add(r);
            recipeFormDirty = false;
            saveRecipes();
            showRecipes();
        });
        contentFrame.addView(sv);
    }

    private void addIngRow(LinearLayout c, @Nullable Ingredient ing) {
        LinearLayout r = new LinearLayout(this); r.setGravity(Gravity.CENTER_VERTICAL);

        EditText n = input("Ime"); if (ing != null) n.setText(ing.name);
        EditText a = input("Kol."); a.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);

        if (ing != null) a.setText(ing.amount);

        Spinner u = new Spinner(this);

        String[] units = {"g", "kg", "ml", "l", "tbst", "tsp", "kos", "strok"};
        u.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, units));

        if (ing != null) {
            for (int i = 0; i < units.length; i++) {
                if (units[i].equals(ing.unit)) u.setSelection(i);
            }
        }

        addDirtyWatcher(n);
        addDirtyWatcher(a);
        addDirtySpinnerWatcher(u);

        r.addView(n, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 2f));
        r.addView(a, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        r.addView(u, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.2f));

        ImageButton d = new ImageButton(this); d.setImageResource(R.drawable.ic_close_24); d.setBackgroundResource(0);
        d.setOnClickListener(v -> {
            c.removeView(r);
            markRecipeFormDirty();
        });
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

                CheckBox sel = new CheckBox(getContext());
                sel.setFocusable(false);
                sel.setFocusableInTouchMode(false);
                sel.setClickable(false);
                l.addView(sel, new LinearLayout.LayoutParams(dp(32), dp(48)));

                ImageView img = new ImageView(getContext()); l.addView(img, new LinearLayout.LayoutParams(dp(80), dp(80)));
                LinearLayout c = new LinearLayout(getContext()); c.setOrientation(LinearLayout.VERTICAL);
                c.setPadding(dp(12), 0, 0, 0);
                TextView title = new TextView(getContext()); title.setTextSize(18); title.setTypeface(null, Typeface.BOLD);
                title.setTextColor(getColorCompat(R.color.shrana_text)); c.addView(title);
                LinearLayout meal = new LinearLayout(getContext()); meal.setOrientation(LinearLayout.HORIZONTAL); meal.setGravity(Gravity.CENTER_VERTICAL);
                meal.setPadding(0, dp(4), 0, 0);
                meal.setVisibility(View.GONE);
                c.addView(meal);
                LinearLayout st = new LinearLayout(getContext()); c.addView(st);
                TextView desc = new TextView(getContext()); desc.setTextSize(14); desc.setMaxLines(1);
                desc.setTextColor(getColorCompat(R.color.shrana_border)); c.addView(desc);
                l.addView(c, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
                
                ImageView h = new ImageView(getContext()); l.addView(h, new LinearLayout.LayoutParams(dp(22), dp(22)));

                ImageButton del = new ImageButton(getContext());
                del.setImageResource(R.drawable.ic_close_24);
                del.setBackgroundResource(0);
                del.setColorFilter(Color.GRAY);
                del.setFocusable(false);
                del.setFocusableInTouchMode(false);
                l.addView(del, new LinearLayout.LayoutParams(dp(40), dp(40)));
                
                v = l;
            }
            Recipe r = getItem(p);
            CheckBox sel = (CheckBox) ((LinearLayout)v).getChildAt(0);
            ImageView i = (ImageView) ((LinearLayout)v).getChildAt(1);
            LinearLayout content = (LinearLayout) ((LinearLayout)v).getChildAt(2);
            TextView title = (TextView) content.getChildAt(0);
            LinearLayout meal = (LinearLayout) content.getChildAt(1);
            LinearLayout stats = (LinearLayout) content.getChildAt(2);
            TextView d = (TextView) content.getChildAt(3);
            ImageView heart = (ImageView) ((LinearLayout)v).getChildAt(3);
            ImageButton del = (ImageButton) ((LinearLayout)v).getChildAt(4);

            sel.setOnCheckedChangeListener(null);
            sel.setChecked(r.selected);
            sel.setVisibility(recipeSelectionMode ? View.VISIBLE : View.GONE);
            sel.setClickable(false);
            sel.setFocusable(false);
            sel.setFocusableInTouchMode(false);

            title.setText(r.title); d.setText(r.description);

            meal.removeAllViews();
            String mealType = r.mealType == null ? "" : r.mealType.trim();
            if (!mealType.isEmpty() && !mealType.equals("null")) {
                int mealIcon = R.drawable.bakery_dining_24px;
                String mealLabel = mealType;
                if (mealType.equalsIgnoreCase("Kosilo")) {
                    mealIcon = R.drawable.lunch_dining_24px;
                } else if (mealType.equalsIgnoreCase("Večerja")) {
                    mealIcon = R.drawable.dinner_dining_24px;
                }

                ImageView mealIv = new ImageView(getContext());
                mealIv.setImageResource(mealIcon);
                mealIv.setColorFilter(COLOR_RECIPE_BROWN);
                meal.addView(mealIv, new LinearLayout.LayoutParams(dp(16), dp(16)));

                TextView mealTv = new TextView(getContext());
                mealTv.setText(mealLabel);
                mealTv.setTextSize(13);
                mealTv.setTextColor(getColorCompat(R.color.shrana_text));
                mealTv.setPadding(dp(4), 0, 0, 0);
                meal.addView(mealTv);
                meal.setVisibility(View.VISIBLE);
            } else {
                meal.setVisibility(View.GONE);
            }

            stats.removeAllViews(); stats.addView(createStat(R.drawable.ic_timer_24, formatRecipeDurationStyled(r.totalTime()), COLOR_TIMER_ICON));
            stats.addView(createStat(R.drawable.local_fire_department_24px, formatCaloriesStat(r.calories), COLOR_FIRE_ICON));
            loadRecipeImage(i, r.imageUri);

            heart.setImageResource(r.favorite ? R.drawable.ic_favorite_24 : 0);

            if (r.favorite) {
                heart.setColorFilter(getColorCompat(R.color.shrana_heart));
            } else {
                heart.clearColorFilter();
            }
            
            del.setOnClickListener(view -> {
                new AlertDialog.Builder(getContext())
                    .setTitle("Izbriši recept")
                    .setMessage("Ali želite izbrisati '" + r.title + "'?")
                    .setNegativeButton("Prekliči", null)
                    .setPositiveButton("Izbriši", (dialog, which) -> {
                        recipes.remove(r);
                        saveRecipes();
                        update(getFilteredRecipes());
                    }).show();
            });

            return v;
        }
    }

    private void loadRecipeImage(ImageView imageView, String imageUri) {
        if (imageUri == null || imageUri.trim().isEmpty() || imageUri.equals("null")) {
            imageView.setImageResource(R.drawable.bg_image_placeholder);
            return;
        }

        try {
            Uri uri = Uri.parse(imageUri);

            getContentResolver().openInputStream(uri).close();

            imageView.setImageURI(uri);
            imageView.setScaleType(ImageView.ScaleType.CENTER_CROP);
        } catch (Exception e) {
            imageView.setImageResource(R.drawable.bg_image_placeholder);
        }
    }

    private void setKeepScreenOn(boolean keepScreenOn) {
        if (keepScreenOn) {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        } else {
            getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        }
    }

    private void showShoppingList() {
        currentScreen = Screen.SHOPPING;
        currentRecipeForBack = null;
        setKeepScreenOn(false);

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
        currentScreen = Screen.TIMERS;
        currentRecipeForBack = null;
        setKeepScreenOn(true);

        markTab(tabTimers);
        contentFrame.removeAllViews();

        LinearLayout root = createScreenRoot("Časovniki");

        timersContentArea = new FrameLayout(this);
        timersContentArea.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        root.addView(timersContentArea);

        Button addTimer = yellowButton("Dodaj", R.drawable.ic_add_black_24);
        addTimer.setOnClickListener(v -> showAddTimerDialog());
        LinearLayout.LayoutParams addParams = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        addParams.setMargins(dp(16), dp(8), dp(16), dp(12));
        addParams.gravity = Gravity.END;
        root.addView(addTimer, addParams);

        contentFrame.addView(root);
        renderTimersContent();

        timerUiHandler.removeCallbacks(timerUiRefresh);
        timerUiHandler.post(timerUiRefresh);
    }

    private void renderTimersContent() {
        if (timersContentArea == null) {
            return;
        }

        ArrayList<String> finishedTimers = syncTimersToNow();
        timersContentArea.removeAllViews();
        timerViewsById.clear();

        if (timers.isEmpty()) {
            LinearLayout emptyState = new LinearLayout(this);
            emptyState.setLayoutParams(new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            emptyState.setGravity(Gravity.CENTER);
            emptyState.setPadding(dp(24), dp(24), dp(24), dp(24));

            TextView instruction = paragraph("Klikni gumb Dodaj za nastavitev novega časovnika.");
            instruction.setTextSize(18);
            instruction.setGravity(Gravity.CENTER);
            emptyState.addView(instruction);
            timersContentArea.addView(emptyState);
        } else {
            ScrollView scrollView = new ScrollView(this);
            scrollView.setLayoutParams(new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

            LinearLayout timersListContainer = new LinearLayout(this);
            timersListContainer.setOrientation(LinearLayout.VERTICAL);
            timersListContainer.setPadding(dp(16), dp(6), dp(16), dp(16));
            scrollView.addView(timersListContainer, new ScrollView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            for (TimerItem timer : timers) {
                timersListContainer.addView(createTimerCard(timer));
            }

            timersContentArea.addView(scrollView);
            updateVisibleTimers();
        }

        if (!finishedTimers.isEmpty()) {
            showFinishedTimersToast(finishedTimers);
        }
    }

    private View createTimerCard(TimerItem timer) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundResource(R.drawable.bg_input);

        LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cardParams.setMargins(0, 0, 0, dp(12));
        card.setLayoutParams(cardParams);
        card.setPadding(dp(14), dp(14), dp(14), dp(14));

        LinearLayout topRow = new LinearLayout(this);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView timeView = new TextView(this);
        timeView.setTextColor(getColorCompat(R.color.shrana_text));
        timeView.setTypeface(null, Typeface.BOLD);
        timeView.setTextSize(34);
        timeView.setText(formatTimerTime(getTimerRemainingMillis(timer)));
        topRow.addView(timeView, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));

        ImageButton deleteButton = iconButton(android.R.drawable.ic_menu_close_clear_cancel, "Prekliči časovnik", COLOR_TIMER_DELETE);
        deleteButton.setOnClickListener(v -> {
            timers.remove(timer);
            saveTimers();
            renderTimersContent();
        });
        topRow.addView(deleteButton, new LinearLayout.LayoutParams(dp(44), dp(44)));

        card.addView(topRow);

        String timerName = timer.getDisplayName();
        if (!timerName.isEmpty()) {
            TextView nameView = paragraph(timerName);
            nameView.setTextSize(18);
            nameView.setPadding(0, dp(4), 0, dp(8));
            card.addView(nameView);
        } else {
            View spacer = new View(this);
            spacer.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(6)));
            card.addView(spacer);
        }

        LinearLayout actionRow = new LinearLayout(this);
        actionRow.setOrientation(LinearLayout.HORIZONTAL);
        actionRow.setGravity(Gravity.END);

        ImageButton pauseButton = iconButton(timer.running ? R.drawable.timer_pause_24px : R.drawable.timer_play_24px, timer.running ? "Pavza" : "Nadaljuj", timer.running ? COLOR_TIMER_DELETE : COLOR_TIMER_RESUME);
        pauseButton.setOnClickListener(v -> {
            if (timer.finished) {
                return;
            }

            if (timer.running) {
                pauseTimer(timer);
            } else {
                resumeTimer(timer);
            }

            renderTimersContent();
        });
        actionRow.addView(pauseButton, new LinearLayout.LayoutParams(dp(44), dp(44)));
        card.addView(actionRow);

        timerViewsById.put(timer.id, new TimerViews(timeView, pauseButton));
        return card;
    }

    private void updateVisibleTimers() {
        for (TimerItem timer : timers) {
            TimerViews views = timerViewsById.get(timer.id);
            if (views == null) {
                continue;
            }

            views.timeView.setText(formatTimerTime(getTimerRemainingMillis(timer)));

            if (timer.finished) {
                views.pauseButton.setEnabled(false);
                views.pauseButton.setAlpha(0.6f);
            } else {
                views.pauseButton.setEnabled(true);
                views.pauseButton.setAlpha(1f);
                views.pauseButton.setImageResource(timer.running ? R.drawable.timer_pause_24px : R.drawable.timer_play_24px);
                views.pauseButton.setColorFilter(timer.running ? COLOR_TIMER_DELETE : COLOR_TIMER_RESUME);
            }
        }
    }

    private void showAddTimerDialog() {
        LinearLayout dialogContent = new LinearLayout(this);
        dialogContent.setOrientation(LinearLayout.VERTICAL);
        dialogContent.setPadding(dp(8), dp(8), dp(8), dp(0));

        EditText nameInput = input("Ime (neobvezno)");
        dialogContent.addView(nameInput);

        TextView selectedDurationView = paragraph("Trajanje: še ni izbrano");
        selectedDurationView.setTextSize(16);
        selectedDurationView.setPadding(0, dp(12), 0, 0);
        dialogContent.addView(selectedDurationView);

        long[] selectedDurationMillis = {0L};
        Button pickDurationButton = yellowButton("Izberi trajanje", R.drawable.ic_timer_24);
        pickDurationButton.setOnClickListener(v -> {
            int initialHours = (int) (selectedDurationMillis[0] / 3600000L);
            int initialMinutes = (int) ((selectedDurationMillis[0] % 3600000L) / 60000L);

            new TimePickerDialog(
                    this,
                    (view, hourOfDay, minute) -> {
                        selectedDurationMillis[0] = (hourOfDay * 3600000L) + (minute * 60000L);
                        selectedDurationView.setText("Trajanje: " + formatTimerTime(selectedDurationMillis[0]));
                    },
                    initialHours,
                    initialMinutes,
                    true
            ).show();
        });

        LinearLayout.LayoutParams buttonParams = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        buttonParams.setMargins(0, dp(12), 0, 0);
        dialogContent.addView(pickDurationButton, buttonParams);

        new AlertDialog.Builder(this)
                .setTitle("Dodaj časovnik")
                .setView(dialogContent)
                .setPositiveButton("Dodaj", (d, w) -> {
                    long totalMillis = selectedDurationMillis[0];

                    if (totalMillis <= 0L) {
                        Toast.makeText(this, "Izberi trajanje časovnika.", Toast.LENGTH_SHORT).show();
                        return;
                    }

                    TimerItem timer = new TimerItem();
                    timer.name = nameInput.getText().toString().trim();
                    timer.durationMillis = totalMillis;
                    timer.remainingMillis = totalMillis;
                    timer.running = true;
                    timer.finished = false;
                    timer.endAtMillis = SystemClock.elapsedRealtime() + totalMillis;

                    timers.add(timer);
                    saveTimers();
                    renderTimersContent();
                })
                .setNegativeButton("Prekliči", null)
                .show();
    }

    private void pauseTimer(TimerItem timer) {
        if (!timer.running || timer.finished) {
            return;
        }

        timer.remainingMillis = getTimerRemainingMillis(timer);
        timer.running = false;
        timer.endAtMillis = -1L;
        saveTimers();
    }

    private void resumeTimer(TimerItem timer) {
        if (timer.running || timer.finished) {
            return;
        }

        if (timer.remainingMillis <= 0L) {
            timer.remainingMillis = timer.durationMillis;
        }

        timer.running = true;
        timer.endAtMillis = SystemClock.elapsedRealtime() + timer.remainingMillis;
        saveTimers();
    }

    private ArrayList<String> syncTimersToNow() {
        ArrayList<String> finishedTimers = new ArrayList<>();
        long now = SystemClock.elapsedRealtime();

        for (TimerItem timer : timers) {
            if (timer.finished || !timer.running) {
                continue;
            }

            long remaining = timer.endAtMillis - now;
            if (remaining <= 0L) {
                timer.running = false;
                timer.finished = true;
                timer.remainingMillis = 0L;
                timer.endAtMillis = -1L;
                finishedTimers.add(timer.getDisplayName());
            }
        }

        if (!finishedTimers.isEmpty()) {
            saveTimers();
        }

        return finishedTimers;
    }

    private void showFinishedTimersToast(ArrayList<String> finishedTimers) {
        if (finishedTimers.isEmpty()) {
            return;
        }

        String message;
        if (finishedTimers.size() == 1) {
            String name = finishedTimers.get(0);
            message = name == null || name.trim().isEmpty() ? "Časovnik je končan!" : "Časovnik \"" + name + "\" je končan!";
        } else {
            message = "Končalo se je " + finishedTimers.size() + " časovnikov.";
        }

        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }

    private long getTimerRemainingMillis(TimerItem timer) {
        if (timer == null) {
            return 0L;
        }

        if (timer.finished) {
            return 0L;
        }

        if (!timer.running) {
            return Math.max(0L, timer.remainingMillis);
        }

        return Math.max(0L, timer.endAtMillis - SystemClock.elapsedRealtime());
    }

    private void loadTimers() {
        timers.clear();

        try {
            JSONArray array = new JSONArray(prefs.getString(KEY_TIMERS, "[]"));
            for (int i = 0; i < array.length(); i++) {
                JSONObject object = array.optJSONObject(i);
                if (object != null) {
                    timers.add(TimerItem.fromJson(object));
                }
            }
        } catch (Exception ignored) {
        }
    }

    private void saveTimers() {
        JSONArray array = new JSONArray();
        for (TimerItem timer : timers) {
            array.put(timer.toJson());
        }

        prefs.edit().putString(KEY_TIMERS, array.toString()).apply();
    }
    private void showAssistant() {
        currentScreen = Screen.ASSISTANT;
        currentRecipeForBack = null;
        setKeepScreenOn(true);

        markTab(tabAssistant); contentFrame.removeAllViews();
        LinearLayout root = createScreenRoot("Pomočnik");
        TextView conv = paragraph("Vprašaj me karkoli o kuhanju!"); root.addView(conv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        EditText q = input("Vprašanje..."); Button send = yellowButton("Pošlji", R.drawable.ic_send_24);
        send.setOnClickListener(v -> { String txt = q.getText().toString(); if (!txt.isEmpty()) { conv.setText(conv.getText() + "\n\nVi: " + txt + "\nShrana: Recept najdeš v zavihku recepti!"); q.setText(""); } });
        root.addView(q); root.addView(send); contentFrame.addView(root);
    }
    private void showCalendar() {
        currentScreen = Screen.CALENDAR;
        currentRecipeForBack = null;
        setKeepScreenOn(false);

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
    private TextView paragraph(CharSequence s) { TextView t = new TextView(this); t.setText(s); t.setTextSize(16); t.setTextColor(getColorCompat(R.color.shrana_text)); return t; }
    private EditText input(String h) { EditText e = new EditText(this); e.setHint(h); e.setBackgroundResource(R.drawable.bg_input); e.setPadding(dp(12), 0, dp(12), 0); e.setTextColor(getColorCompat(R.color.shrana_text)); e.setHintTextColor(getColorCompat(R.color.shrana_border)); e.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(52))); return e; }
    private EditText multiInput(String h) { EditText e = input(h); e.setSingleLine(false); e.setMinLines(3); e.setGravity(Gravity.TOP); e.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(110))); return e; }
    private Button yellowButton(String s, int icon) { Button b = new Button(this); b.setText(s); b.setBackgroundResource(R.drawable.bg_button_yellow); b.setAllCaps(false); if (icon != 0) b.setCompoundDrawablesWithIntrinsicBounds(icon, 0, 0, 0); b.setCompoundDrawablePadding(dp(6)); return b; }
    private ImageButton iconButton(int i, String d) { return iconButton(i, d, 0); }
    private ImageButton iconButton(int i, String d, int tintColor) { ImageButton b = new ImageButton(this); b.setImageResource(i); b.setContentDescription(d); b.setBackgroundResource(R.drawable.bg_button_light); if (tintColor != 0) b.setColorFilter(tintColor); b.setPadding(dp(10), dp(10), dp(10), dp(10)); return b; }
    private Button smallButton(String s) { Button b = new Button(this); b.setText(s); b.setAllCaps(false); b.setBackgroundResource(R.drawable.bg_button_light); b.setTextColor(getColorCompat(R.color.shrana_text)); return b; }
    private void markTab(Button s) { Button[] ts = {tabCalendar, tabShopping, tabRecipes, tabTimers, tabAssistant}; for (Button t : ts) { boolean sel = t == s; t.setBackgroundResource(sel ? R.drawable.bg_tab_selected : R.drawable.bg_tab_normal); t.setTextColor(getColorCompat(sel ? R.color.black : R.color.shrana_text)); } }
    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density + 0.5f); }
    private int getColorCompat(int id) { return getResources().getColor(id, getTheme()); }
    private int getInt(EditText in, int def) { try { return Integer.parseInt(in.getText().toString().trim()); } catch (Exception e) { return def; } }
    private String formatMinutesAsHoursAndMinutes(int totalMinutes) {
        int safeMinutes = Math.max(0, totalMinutes);
        int hours = safeMinutes / 60;
        int minutes = safeMinutes % 60;
        return String.format(Locale.ROOT, "%02d:%02d", hours, minutes);
    }
    private CharSequence formatRecipeDurationStyled(int totalMinutes) {
        int safeMinutes = Math.max(0, totalMinutes);
        int hours = safeMinutes / 60;
        int minutes = safeMinutes % 60;
        SpannableStringBuilder sb = new SpannableStringBuilder();

        if (hours > 0) {
            appendBoldNumber(sb, hours);
            sb.append(" h");
        }

        if (minutes > 0 || hours == 0) {
            if (sb.length() > 0) {
                sb.append(' ');
            }
            appendBoldNumber(sb, minutes);
            sb.append(" min");
        }

        return sb;
    }
    private CharSequence formatCaloriesStat(int calories) {
        SpannableStringBuilder sb = new SpannableStringBuilder();
        appendBoldNumber(sb, Math.max(0, calories));
        sb.append(" kcal");
        return sb;
    }
    private void appendBoldNumber(SpannableStringBuilder sb, int value) {
        int start = sb.length();
        sb.append(String.valueOf(value));
        sb.setSpan(new StyleSpan(Typeface.BOLD), start, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    }
    private String formatTimerTime(long ms) { long s = ms / 1000; long h = s / 3600; long m = (s % 3600) / 60; long sec = s % 60; return String.format(Locale.ROOT, "%02d:%02d:%02d", h, m, sec); }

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
        boolean selected = false; // Transcient selection state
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
            Recipe r = new Recipe();

            if (o == null) {
                return r;
            }

            r.id = o.optString("id", UUID.randomUUID().toString());
            if (r.id == null || r.id.trim().isEmpty() || r.id.equals("null")) {
                r.id = UUID.randomUUID().toString();
            }

            r.title = o.optString("title", "");
            r.description = o.optString("description", "");
            r.prepTime = o.optInt("prepTime", 0);
            r.cookTime = o.optInt("cookTime", 0);
            r.calories = o.optInt("calories", 0);
            r.steps = o.optString("steps", "");
            r.comment = o.optString("comment", "");
            r.favorite = o.optBoolean("favorite", false);

            String img = o.optString("imageUri", "");
            if (img == null || img.trim().isEmpty() || img.equals("null")) {
                r.imageUri = null;
            } else {
                r.imageUri = img;
            }

            String meal = o.optString("mealType", "");
            if (meal == null || meal.trim().isEmpty() || meal.equals("null")) {
                r.mealType = null;
            } else {
                r.mealType = meal;
            }

            JSONArray ia = o.optJSONArray("ingredients");
            if (ia != null) {
                for (int i = 0; i < ia.length(); i++) {
                    JSONObject ingredientObject = ia.optJSONObject(i);

                    if (ingredientObject != null) {
                        r.ingredients.add(Ingredient.fromJson(ingredientObject));
                    }
                }
            }

            JSONArray ta = o.optJSONArray("tags");
            if (ta != null) {
                for (int i = 0; i < ta.length(); i++) {
                    String tag = ta.optString(i, "").trim();

                    if (!tag.isEmpty() && !tag.equals("null")) {
                        r.tags.add(tag);
                    }
                }
            }

            return r;
        }
    }
    private static class Ingredient {
        String name, amount, unit; Ingredient(String n, String a, String u) { name = n; amount = a; unit = u; }
        JSONObject toJson() { JSONObject o = new JSONObject(); try { o.put("name", name); o.put("amount", amount); o.put("unit", unit); } catch (Exception ignored) {} return o; }

        static Ingredient fromJson(JSONObject o) {
            if (o == null) {
                return new Ingredient("", "", "");
            }

            return new Ingredient(
                    o.optString("name", ""),
                    o.optString("amount", ""),
                    o.optString("unit", "")
            );
        }
    }
    private static class TimerItem {
        String id = UUID.randomUUID().toString();
        String name = "";
        long durationMillis = 0L;
        long remainingMillis = 0L;
        long endAtMillis = -1L;
        boolean running = false;
        boolean finished = false;

        String getDisplayName() {
            return name == null ? "" : name.trim();
        }

        JSONObject toJson() {
            JSONObject o = new JSONObject();
            try {
                o.put("id", id);
                o.put("name", name);
                o.put("durationMillis", durationMillis);
                o.put("remainingMillis", remainingMillis);
                o.put("endAtMillis", endAtMillis);
                o.put("running", running);
                o.put("finished", finished);
            } catch (Exception ignored) {
            }
            return o;
        }

        static TimerItem fromJson(JSONObject o) {
            TimerItem timer = new TimerItem();
            if (o == null) {
                return timer;
            }

            timer.id = o.optString("id", UUID.randomUUID().toString());
            if (timer.id == null || timer.id.trim().isEmpty() || timer.id.equals("null")) {
                timer.id = UUID.randomUUID().toString();
            }

            timer.name = o.optString("name", "");
            timer.durationMillis = Math.max(0L, o.optLong("durationMillis", 0L));
            timer.remainingMillis = Math.max(0L, o.optLong("remainingMillis", timer.durationMillis));
            timer.endAtMillis = o.optLong("endAtMillis", -1L);
            timer.running = o.optBoolean("running", false);
            timer.finished = o.optBoolean("finished", false);

            if (timer.durationMillis <= 0L) {
                timer.durationMillis = timer.remainingMillis;
            }

            if (timer.finished) {
                timer.running = false;
                timer.remainingMillis = 0L;
                timer.endAtMillis = -1L;
            } else if (timer.running && timer.endAtMillis <= 0L) {
                timer.endAtMillis = SystemClock.elapsedRealtime() + timer.remainingMillis;
            }

            return timer;
        }
    }
    private static class TimerViews {
        final TextView timeView;
        final ImageButton pauseButton;

        TimerViews(TextView timeView, ImageButton pauseButton) {
            this.timeView = timeView;
            this.pauseButton = pauseButton;
        }
    }
    private static class ShoppingItem { String name; boolean checked; ShoppingItem(String n, boolean c) { name = n; checked = c; } }

    private static class FlowLayout extends ViewGroup {
        FlowLayout(Context context) {
            super(context);
        }

        FlowLayout(Context context, android.util.AttributeSet attrs) {
            super(context, attrs);
        }

        FlowLayout(Context context, android.util.AttributeSet attrs, int defStyleAttr) {
            super(context, attrs, defStyleAttr);
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            int widthSize = MeasureSpec.getSize(widthMeasureSpec);
            int widthMode = MeasureSpec.getMode(widthMeasureSpec);
            int heightMode = MeasureSpec.getMode(heightMeasureSpec);

            int widthUsed = 0;
            int lineHeight = 0;
            int totalHeight = getPaddingTop() + getPaddingBottom();
            int maxLineWidth = 0;

            int childCount = getChildCount();
            for (int i = 0; i < childCount; i++) {
                View child = getChildAt(i);
                if (child.getVisibility() == GONE) continue;

                measureChildWithMargins(child, widthMeasureSpec, 0, heightMeasureSpec, totalHeight);
                MarginLayoutParams lp = (MarginLayoutParams) child.getLayoutParams();
                int childWidth = child.getMeasuredWidth() + lp.leftMargin + lp.rightMargin;
                int childHeight = child.getMeasuredHeight() + lp.topMargin + lp.bottomMargin;

                if (widthMode != MeasureSpec.UNSPECIFIED && widthUsed > 0 && widthUsed + childWidth > widthSize - getPaddingLeft() - getPaddingRight()) {
                    totalHeight += lineHeight;
                    maxLineWidth = Math.max(maxLineWidth, widthUsed);
                    widthUsed = 0;
                    lineHeight = 0;
                }

                widthUsed += childWidth;
                lineHeight = Math.max(lineHeight, childHeight);
            }

            totalHeight += lineHeight;
            maxLineWidth = Math.max(maxLineWidth, widthUsed);

            int measuredWidth = widthMode == MeasureSpec.EXACTLY ? widthSize : maxLineWidth + getPaddingLeft() + getPaddingRight();
            int measuredHeight = heightMode == MeasureSpec.EXACTLY ? MeasureSpec.getSize(heightMeasureSpec) : totalHeight;
            setMeasuredDimension(measuredWidth, measuredHeight);
        }

        @Override
        protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
            int availableWidth = right - left - getPaddingLeft() - getPaddingRight();
            int x = getPaddingLeft();
            int y = getPaddingTop();
            int lineHeight = 0;

            int childCount = getChildCount();
            for (int i = 0; i < childCount; i++) {
                View child = getChildAt(i);
                if (child.getVisibility() == GONE) continue;

                MarginLayoutParams lp = (MarginLayoutParams) child.getLayoutParams();
                int childWidth = child.getMeasuredWidth();
                int childHeight = child.getMeasuredHeight();

                int childTotalWidth = childWidth + lp.leftMargin + lp.rightMargin;
                int childTotalHeight = childHeight + lp.topMargin + lp.bottomMargin;

                if (x > getPaddingLeft() && x + childTotalWidth > getPaddingLeft() + availableWidth) {
                    x = getPaddingLeft();
                    y += lineHeight;
                    lineHeight = 0;
                }

                int childLeft = x + lp.leftMargin;
                int childTop = y + lp.topMargin;
                child.layout(childLeft, childTop, childLeft + childWidth, childTop + childHeight);

                x += childTotalWidth;
                lineHeight = Math.max(lineHeight, childTotalHeight);
            }
        }

        @Override
        protected LayoutParams generateDefaultLayoutParams() {
            return new MarginLayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        }

        @Override
        protected LayoutParams generateLayoutParams(LayoutParams p) {
            return new MarginLayoutParams(p);
        }

        @Override
        public LayoutParams generateLayoutParams(android.util.AttributeSet attrs) {
            return new MarginLayoutParams(getContext(), attrs);
        }

        @Override
        protected boolean checkLayoutParams(LayoutParams p) {
            return p instanceof MarginLayoutParams;
        }
    }
}
