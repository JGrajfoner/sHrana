package si.uni_lj.fe.tnuv.shrana;

import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.CountDownTimer;
import android.text.Editable;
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
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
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
import java.util.Locale;
import java.util.Map;

public class MainActivity extends AppCompatActivity {

    private static final String PREFS_NAME = "shrana_podatki";
    private static final String KEY_RECEPTI = "recepti";
    private static final String KEY_SEZNAM = "nakupovalni_seznam";
    private static final String KEY_KOLEDAR = "koledar";

    private FrameLayout contentFrame;
    private Button tabCalendar;
    private Button tabShopping;
    private Button tabRecipes;
    private Button tabTimers;
    private Button tabAssistant;

    private final ArrayList<Recipe> recipes = new ArrayList<>();
    private final ArrayList<Recipe> shownRecipes = new ArrayList<>();
    private final ArrayList<ShoppingItem> shoppingItems = new ArrayList<>();
    private final Map<String, String> mealPlan = new HashMap<>();

    private SharedPreferences prefs;
    private CountDownTimer currentTimer;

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
        if (currentTimer != null) {
            currentTimer.cancel();
        }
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
        search.setSingleLine(true);
        search.setBackgroundResource(R.drawable.bg_input);
        search.setPadding(dp(12), 0, dp(12), 0);
        searchRow.addView(search, new LinearLayout.LayoutParams(0, dp(48), 1));

        ImageButton filter = iconButton(R.drawable.ic_filter_list_24, "Filtri");
        searchRow.addView(filter, new LinearLayout.LayoutParams(dp(52), dp(48)));

        ImageButton favorites = iconButton(R.drawable.ic_favorite_border_24, "Priljubljeni recepti");
        searchRow.addView(favorites, new LinearLayout.LayoutParams(dp(52), dp(48)));
        root.addView(searchRow);

        ListView list = new ListView(this);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, getRecipeRows("", false));
        list.setAdapter(adapter);
        list.setOnItemClickListener((parent, view, position, id) -> {
            if (position < shownRecipes.size()) {
                showRecipeDetail(shownRecipes.get(position));
            }
        });
        root.addView(list, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        LinearLayout bottom = new LinearLayout(this);
        bottom.setGravity(Gravity.END);
        bottom.setPadding(dp(16), dp(8), dp(16), dp(8));
        Button add = yellowButton("Dodaj", R.drawable.ic_add_black_24);
        add.setOnClickListener(v -> showAddRecipe());
        bottom.addView(add, new LinearLayout.LayoutParams(dp(150), dp(48)));
        root.addView(bottom);

        search.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) { }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                adapter.clear();
                adapter.addAll(getRecipeRows(s.toString(), false));
                adapter.notifyDataSetChanged();
            }

            @Override
            public void afterTextChanged(Editable s) { }
        });

        filter.setOnClickListener(v -> Toast.makeText(this, "Filtre lahko kasneje razširita po obroku, kalorijah in času.", Toast.LENGTH_SHORT).show());

        favorites.setOnClickListener(v -> {
            adapter.clear();
            adapter.addAll(getRecipeRows(search.getText().toString(), true));
            adapter.notifyDataSetChanged();
            Toast.makeText(this, "Prikazujem priljubljene recepte.", Toast.LENGTH_SHORT).show();
        });

        contentFrame.addView(root);
    }

    private ArrayList<String> getRecipeRows(String query, boolean favoritesOnly) {
        shownRecipes.clear();
        ArrayList<String> rows = new ArrayList<>();
        String q = query == null ? "" : query.toLowerCase(Locale.ROOT).trim();
        for (Recipe recipe : recipes) {
            boolean matchesQuery = recipe.title.toLowerCase(Locale.ROOT).contains(q)
                    || recipe.description.toLowerCase(Locale.ROOT).contains(q);
            boolean matchesFavorite = !favoritesOnly || recipe.favorite;
            if (matchesQuery && matchesFavorite) {
                shownRecipes.add(recipe);
                rows.add(recipe.title + "\nČas: " + recipe.totalTime + " min    Kalorije: " + recipe.calories + " kcal\n" + recipe.description);
            }
        }
        if (rows.isEmpty()) {
            rows.add("Ni zadetkov.");
        }
        return rows;
    }

    private void showRecipeDetail(Recipe recipe) {
        if (recipe == null || "Ni zadetkov.".equals(recipe.title)) {
            return;
        }

        markTab(tabRecipes);
        contentFrame.removeAllViews();

        ScrollView scrollView = new ScrollView(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(14), dp(18), dp(24));
        scrollView.addView(root);

        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        ImageButton back = iconButton(R.drawable.ic_arrow_back_24, "Nazaj");
        ImageButton heart = iconButton(recipe.favorite ? R.drawable.ic_favorite_24 : R.drawable.ic_favorite_border_24, "Priljubljeno");
        TextView spacer = new TextView(this);
        top.addView(back, new LinearLayout.LayoutParams(dp(52), dp(44)));
        top.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1));
        top.addView(heart, new LinearLayout.LayoutParams(dp(52), dp(44)));
        root.addView(top);

        TextView imagePlaceholder = new TextView(this);
        imagePlaceholder.setText("Slika recepta");
        imagePlaceholder.setGravity(Gravity.CENTER);
        imagePlaceholder.setBackgroundResource(R.drawable.bg_image_placeholder);
        root.addView(imagePlaceholder, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(160)));

        TextView title = titleView(recipe.title);
        title.setPadding(0, dp(18), 0, dp(4));
        root.addView(title);
        root.addView(paragraph(recipe.description));
        root.addView(paragraph("Priprava: " + recipe.prepTime + " min   Kuhanje: " + recipe.cookTime + " min   Skupaj: " + recipe.totalTime + " min   " + recipe.calories + " kcal"));

        LinearLayout ingredientTitle = new LinearLayout(this);
        ingredientTitle.setGravity(Gravity.CENTER_VERTICAL);
        TextView sestavine = sectionTitle("Sestavine");
        Button addToList = yellowButton("Na seznam", R.drawable.ic_shopping_cart_24);
        ingredientTitle.addView(sestavine, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        ingredientTitle.addView(addToList, new LinearLayout.LayoutParams(dp(140), dp(46)));
        root.addView(ingredientTitle);
        root.addView(paragraph(recipe.ingredients));

        root.addView(sectionTitle("Priprava"));
        root.addView(paragraph(recipe.steps));
        root.addView(sectionTitle("Komentarji"));
        root.addView(paragraph(recipe.comment.isEmpty() ? "Ni komentarjev." : recipe.comment));

        back.setOnClickListener(v -> showRecipes());
        heart.setOnClickListener(v -> {
            recipe.favorite = !recipe.favorite;
            heart.setImageResource(recipe.favorite ? R.drawable.ic_favorite_24 : R.drawable.ic_favorite_border_24);
            saveRecipes();
        });
        addToList.setOnClickListener(v -> {
            addIngredientsToShoppingList(recipe.ingredients);
            Toast.makeText(this, "Sestavine dodane na nakupovalni seznam.", Toast.LENGTH_SHORT).show();
        });

        contentFrame.addView(scrollView);
    }

    private void showAddRecipe() {
        markTab(tabRecipes);
        contentFrame.removeAllViews();

        ScrollView scroll = new ScrollView(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(14), dp(18), dp(24));
        scroll.addView(root);

        TextView title = titleView("Dodaj nov recept");
        root.addView(title);

        EditText inputTitle = input("Ime recepta");
        EditText prep = input("Čas priprave v minutah");
        EditText cook = input("Čas kuhanja v minutah");
        EditText calories = input("Kalorije");
        EditText desc = multiInput("Kratek opis");
        EditText ingredients = multiInput("Sestavine, vsaka v svoji vrstici");
        EditText steps = multiInput("Priprava");
        EditText comment = input("Komentarji");

        root.addView(inputTitle);
        root.addView(prep);
        root.addView(cook);
        root.addView(calories);
        root.addView(desc);
        root.addView(ingredients);
        root.addView(steps);
        root.addView(comment);

        LinearLayout buttons = new LinearLayout(this);
        buttons.setGravity(Gravity.CENTER_VERTICAL);
        Button cancel = smallButton("Prekliči");
        Button save = yellowButton("Shrani", R.drawable.ic_add_black_24);
        buttons.addView(cancel, new LinearLayout.LayoutParams(0, dp(50), 1));
        buttons.addView(save, new LinearLayout.LayoutParams(0, dp(50), 1));
        root.addView(buttons);

        cancel.setOnClickListener(v -> confirmCancel());
        save.setOnClickListener(v -> {
            String newTitle = inputTitle.getText().toString().trim();
            if (newTitle.isEmpty()) {
                inputTitle.setError("Vpiši ime recepta");
                return;
            }
            Recipe recipe = new Recipe(
                    newTitle,
                    desc.getText().toString().trim(),
                    getInt(prep, 0),
                    getInt(cook, 0),
                    getInt(calories, 0),
                    ingredients.getText().toString().trim(),
                    steps.getText().toString().trim(),
                    comment.getText().toString().trim(),
                    false
            );
            recipes.add(recipe);
            saveRecipes();
            Toast.makeText(this, "Recept shranjen.", Toast.LENGTH_SHORT).show();
            showRecipes();
        });

        contentFrame.addView(scroll);
    }

    private void confirmCancel() {
        new AlertDialog.Builder(this)
                .setTitle("Prekliči vnos?")
                .setMessage("Ali ste prepričani, da želite preklicati ustvarjanje recepta?")
                .setNegativeButton("Ne", null)
                .setPositiveButton("Da", (dialog, which) -> showRecipes())
                .show();
    }

    private void showShoppingList() {
        markTab(tabShopping);
        contentFrame.removeAllViews();

        LinearLayout root = createScreenRoot("Nakupovalni seznam");
        CheckBox selectAll = new CheckBox(this);
        selectAll.setText("Izberi vse");
        selectAll.setPadding(dp(16), 0, 0, 0);
        root.addView(selectAll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48)));

        ScrollView scroll = new ScrollView(this);
        LinearLayout listContainer = new LinearLayout(this);
        listContainer.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(listContainer);
        root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        LinearLayout bottom = new LinearLayout(this);
        bottom.setGravity(Gravity.END);
        bottom.setPadding(dp(16), dp(8), dp(16), dp(8));
        Button add = yellowButton("Dodaj na seznam", R.drawable.ic_add_black_24);
        bottom.addView(add, new LinearLayout.LayoutParams(dp(190), dp(48)));
        root.addView(bottom);

        renderShoppingItems(listContainer);
        selectAll.setOnCheckedChangeListener((buttonView, isChecked) -> {
            for (ShoppingItem item : shoppingItems) {
                item.checked = isChecked;
            }
            saveShoppingItems();
            renderShoppingItems(listContainer);
        });
        add.setOnClickListener(v -> askForShoppingItem(listContainer));

        contentFrame.addView(root);
    }

    private void renderShoppingItems(LinearLayout listContainer) {
        listContainer.removeAllViews();
        if (shoppingItems.isEmpty()) {
            TextView empty = paragraph("Seznam je prazen. Dodaj sestavine iz recepta ali ročno dodaj izdelek.");
            empty.setPadding(dp(16), dp(20), dp(16), dp(20));
            listContainer.addView(empty);
            return;
        }
        for (ShoppingItem item : shoppingItems) {
            CheckBox checkBox = new CheckBox(this);
            checkBox.setText(item.name);
            checkBox.setTextSize(18);
            checkBox.setChecked(item.checked);
            checkBox.setPadding(dp(16), 0, dp(16), 0);
            checkBox.setOnCheckedChangeListener((buttonView, isChecked) -> {
                item.checked = isChecked;
                saveShoppingItems();
            });
            listContainer.addView(checkBox, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(54)));
        }
    }

    private void askForShoppingItem(LinearLayout listContainer) {
        EditText input = input("Npr. 500 g piščančje meso");
        new AlertDialog.Builder(this)
                .setTitle("Dodaj izdelek")
                .setView(input)
                .setNegativeButton("Prekliči", null)
                .setPositiveButton("Dodaj", (dialog, which) -> {
                    String value = input.getText().toString().trim();
                    if (!value.isEmpty()) {
                        shoppingItems.add(new ShoppingItem(value, false));
                        saveShoppingItems();
                        renderShoppingItems(listContainer);
                    }
                })
                .show();
    }

    private void addIngredientsToShoppingList(String ingredientsText) {
        String[] lines = ingredientsText.split("\\n");
        for (String line : lines) {
            String value = line.trim();
            if (!value.isEmpty()) {
                shoppingItems.add(new ShoppingItem(value, false));
            }
        }
        saveShoppingItems();
    }

    private void showTimers() {
        markTab(tabTimers);
        contentFrame.removeAllViews();

        LinearLayout root = createScreenRoot("Časovniki");
        root.setGravity(Gravity.CENTER_HORIZONTAL);

        TextView timerText = titleView("00:00");
        timerText.setTextSize(46);
        timerText.setGravity(Gravity.CENTER);
        root.addView(timerText, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(90)));

        EditText name = input("Ime časovnika, npr. Govedina");
        EditText minutes = input("Minute");
        root.addView(name);
        root.addView(minutes);

        LinearLayout buttons = new LinearLayout(this);
        Button start = yellowButton("Začni", R.drawable.ic_timer_24);
        Button stop = smallButton("Ustavi");
        buttons.addView(start, new LinearLayout.LayoutParams(0, dp(50), 1));
        buttons.addView(stop, new LinearLayout.LayoutParams(0, dp(50), 1));
        root.addView(buttons);

        TextView status = paragraph("Dodaj časovnik s klikom na Začni.");
        status.setGravity(Gravity.CENTER);
        root.addView(status);

        start.setOnClickListener(v -> {
            int mins = getInt(minutes, 0);
            if (mins <= 0) {
                minutes.setError("Vpiši minute");
                return;
            }
            if (currentTimer != null) {
                currentTimer.cancel();
            }
            String timerName = name.getText().toString().trim().isEmpty() ? "Časovnik" : name.getText().toString().trim();
            status.setText(timerName);
            long millis = mins * 60L * 1000L;
            currentTimer = new CountDownTimer(millis, 1000) {
                @Override
                public void onTick(long millisUntilFinished) {
                    timerText.setText(formatTime(millisUntilFinished));
                }

                @Override
                public void onFinish() {
                    timerText.setText("00:00");
                    status.setText(timerName + " je končan.");
                    Toast.makeText(MainActivity.this, timerName + " je končan.", Toast.LENGTH_LONG).show();
                }
            };
            currentTimer.start();
        });

        stop.setOnClickListener(v -> {
            if (currentTimer != null) {
                currentTimer.cancel();
            }
            timerText.setText("00:00");
            status.setText("Časovnik ustavljen.");
        });

        contentFrame.addView(root);
    }

    private void showAssistant() {
        markTab(tabAssistant);
        contentFrame.removeAllViews();

        LinearLayout root = createScreenRoot("Pomočnik");

        TextView conversation = paragraph("Kako vam lahko pomagam glede kuhanja?\n\nPomočnik zaenkrat odgovarja s preprostimi pravili, kasneje pa ga lahko povežeta z zaledjem ali API-jem.");
        conversation.setPadding(dp(16), dp(16), dp(16), dp(16));
        root.addView(conversation, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        LinearLayout inputRow = new LinearLayout(this);
        inputRow.setPadding(dp(16), dp(8), dp(16), dp(8));
        EditText question = input("Vprašaj pomočnika ...");
        Button send = yellowButton("Pošlji", R.drawable.ic_send_24);
        inputRow.addView(question, new LinearLayout.LayoutParams(0, dp(52), 1));
        inputRow.addView(send, new LinearLayout.LayoutParams(dp(110), dp(52)));
        root.addView(inputRow);

        send.setOnClickListener(v -> {
            String q = question.getText().toString().trim();
            if (q.isEmpty()) {
                return;
            }
            String answer = assistantAnswer(q);
            conversation.setText(conversation.getText() + "\n\nVi: " + q + "\nPomočnik: " + answer);
            question.setText("");
        });

        contentFrame.addView(root);
    }

    private String assistantAnswer(String question) {
        String q = question.toLowerCase(Locale.ROOT);
        if (q.contains("jajc")) {
            return "Jajca kuhaj približno 8–10 minut za trdo kuhana jajca.";
        }
        if (q.contains("testen")) {
            return "Testenine kuhaj v slani vodi in jih poskusi minuto pred časom na embalaži.";
        }
        if (q.contains("pišč") || q.contains("piscan")) {
            return "Piščanca peci do varne notranje temperature. Pri prototipu lahko dodata tudi časovnik.";
        }
        return "Zaenkrat znam osnovne nasvete. To vprašanje lahko kasneje pošljeta na strežnik ali AI API.";
    }

    private void showCalendar() {
        markTab(tabCalendar);
        contentFrame.removeAllViews();

        LinearLayout root = createScreenRoot("Koledar");
        ScrollView scroll = new ScrollView(this);
        LinearLayout days = new LinearLayout(this);
        days.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(days);
        root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        Calendar calendar = Calendar.getInstance();
        SimpleDateFormat keyFormat = new SimpleDateFormat("yyyy-MM-dd", Locale.ROOT);
        SimpleDateFormat labelFormat = new SimpleDateFormat("dd. MMM", new Locale("sl", "SI"));

        for (int i = 0; i < 10; i++) {
            String key = keyFormat.format(calendar.getTime());
            String label = labelFormat.format(calendar.getTime());
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(16), dp(8), dp(16), dp(8));

            TextView text = new TextView(this);
            String meals = mealPlan.containsKey(key) ? "\n" + mealPlan.get(key) : "";
            text.setText(label + meals);
            text.setTextSize(22);
            text.setTypeface(Typeface.DEFAULT_BOLD);
            ImageButton add = iconButton(R.drawable.ic_add_24, "Dodaj obrok");
            add.setOnClickListener(v -> askForMeal(key, label));

            row.addView(text, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            row.addView(add, new LinearLayout.LayoutParams(dp(48), dp(48)));
            days.addView(row);
            calendar.add(Calendar.DAY_OF_MONTH, 1);
        }

        contentFrame.addView(root);
    }

    private void askForMeal(String key, String label) {
        EditText input = input("Npr. Zajtrk: ovsena kaša");
        new AlertDialog.Builder(this)
                .setTitle("Dodaj obrok za " + label)
                .setView(input)
                .setNegativeButton("Prekliči", null)
                .setPositiveButton("Shrani", (dialog, which) -> {
                    String value = input.getText().toString().trim();
                    if (!value.isEmpty()) {
                        String existing = mealPlan.containsKey(key) ? mealPlan.get(key) + "\n" : "";
                        mealPlan.put(key, existing + value);
                        saveMealPlan();
                        showCalendar();
                    }
                })
                .show();
    }

    private LinearLayout createScreenRoot(String title) {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(getColorCompat(R.color.shrana_background));
        TextView titleView = titleView(title);
        titleView.setPadding(dp(16), dp(16), dp(16), dp(8));
        root.addView(titleView);
        return root;
    }

    private TextView titleView(String text) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextSize(28);
        view.setTypeface(Typeface.DEFAULT_BOLD);
        view.setTextColor(getColorCompat(R.color.shrana_text));
        return view;
    }

    private TextView sectionTitle(String text) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextSize(20);
        view.setTypeface(Typeface.DEFAULT_BOLD);
        view.setPadding(0, dp(18), 0, dp(6));
        return view;
    }

    private TextView paragraph(String text) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextSize(16);
        view.setTextColor(getColorCompat(R.color.shrana_text));
        view.setLineSpacing(dp(2), 1.0f);
        return view;
    }

    private EditText input(String hint) {
        EditText editText = new EditText(this);
        editText.setHint(hint);
        editText.setSingleLine(true);
        editText.setBackgroundResource(R.drawable.bg_input);
        editText.setPadding(dp(12), 0, dp(12), 0);
        editText.setTextSize(16);
        editText.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(52)));
        return editText;
    }

    private EditText multiInput(String hint) {
        EditText editText = input(hint);
        editText.setSingleLine(false);
        editText.setMinLines(3);
        editText.setGravity(Gravity.TOP | Gravity.START);
        editText.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(110)));
        return editText;
    }

    private Button yellowButton(String text) {
        return yellowButton(text, 0);
    }

    private Button yellowButton(String text, int iconDrawableId) {
        Button button = new Button(this);
        button.setText(text);
        button.setAllCaps(false);
        button.setTextColor(getColorCompat(R.color.black));
        button.setTypeface(Typeface.DEFAULT_BOLD);
        button.setBackgroundResource(R.drawable.bg_button_yellow);
        if (iconDrawableId != 0) {
            button.setCompoundDrawablesWithIntrinsicBounds(iconDrawableId, 0, 0, 0);
            button.setCompoundDrawablePadding(dp(6));
        }
        return button;
    }

    private ImageButton iconButton(int iconDrawableId, String description) {
        ImageButton button = new ImageButton(this);
        button.setImageResource(iconDrawableId);
        button.setContentDescription(description);
        button.setBackgroundResource(R.drawable.bg_button_light);
        button.setScaleType(ImageButton.ScaleType.CENTER);
        button.setPadding(dp(10), dp(10), dp(10), dp(10));
        return button;
    }

    private Button smallButton(String text) {
        Button button = new Button(this);
        button.setText(text);
        button.setAllCaps(false);
        button.setTextColor(getColorCompat(R.color.shrana_text));
        button.setBackgroundResource(R.drawable.bg_button_light);
        return button;
    }

    private void markTab(Button selected) {
        Button[] tabs = {tabCalendar, tabShopping, tabRecipes, tabTimers, tabAssistant};
        for (Button tab : tabs) {
            boolean isSelected = tab == selected;
            tab.setBackgroundResource(isSelected ? R.drawable.bg_tab_selected : R.drawable.bg_tab_normal);
            tab.setTextColor(getColorCompat(isSelected ? R.color.black : R.color.shrana_text));
        }
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    private int getColorCompat(int colorId) {
        return getResources().getColor(colorId, getTheme());
    }

    private int getInt(EditText input, int fallback) {
        try {
            return Integer.parseInt(input.getText().toString().trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private String formatTime(long millis) {
        long totalSeconds = millis / 1000;
        long minutes = totalSeconds / 60;
        long seconds = totalSeconds % 60;
        return String.format(Locale.ROOT, "%02d:%02d", minutes, seconds);
    }

    private void loadRecipes() {
        recipes.clear();
        String data = prefs.getString(KEY_RECEPTI, "");
        if (data == null || data.isEmpty()) {
            recipes.add(new Recipe("Piščančja rižota", "Hiter recept za kosilo.", 10, 25, 540,
                    "300 g piščančje meso\n200 g riž\n1 čebula\n500 ml jušna osnova",
                    "1. Prepraži čebulo.\n2. Dodaj piščanca.\n3. Dodaj riž in jušno osnovo.\n4. Kuhaj do mehkega.", "", true));
            recipes.add(new Recipe("Testenine s paradižnikom", "Preprosta večerja.", 5, 15, 430,
                    "250 g testenine\n250 ml paradižnikova mezga\n1 strok česna\nparmezan",
                    "1. Skuhaj testenine.\n2. Pripravi omako.\n3. Zmešaj in postrezi.", "", false));
            saveRecipes();
            return;
        }
        try {
            JSONArray array = new JSONArray(data);
            for (int i = 0; i < array.length(); i++) {
                recipes.add(Recipe.fromJson(array.getJSONObject(i)));
            }
        } catch (JSONException e) {
            Toast.makeText(this, "Napaka pri branju receptov.", Toast.LENGTH_SHORT).show();
        }
    }

    private void saveRecipes() {
        JSONArray array = new JSONArray();
        for (Recipe recipe : recipes) {
            array.put(recipe.toJson());
        }
        prefs.edit().putString(KEY_RECEPTI, array.toString()).apply();
    }

    private void loadShoppingItems() {
        shoppingItems.clear();
        String data = prefs.getString(KEY_SEZNAM, "[]");
        try {
            JSONArray array = new JSONArray(data);
            for (int i = 0; i < array.length(); i++) {
                JSONObject obj = array.getJSONObject(i);
                shoppingItems.add(new ShoppingItem(obj.optString("name"), obj.optBoolean("checked")));
            }
        } catch (JSONException e) {
            Toast.makeText(this, "Napaka pri branju seznama.", Toast.LENGTH_SHORT).show();
        }
    }

    private void saveShoppingItems() {
        JSONArray array = new JSONArray();
        for (ShoppingItem item : shoppingItems) {
            JSONObject obj = new JSONObject();
            try {
                obj.put("name", item.name);
                obj.put("checked", item.checked);
                array.put(obj);
            } catch (JSONException ignored) { }
        }
        prefs.edit().putString(KEY_SEZNAM, array.toString()).apply();
    }

    private void loadMealPlan() {
        mealPlan.clear();
        String data = prefs.getString(KEY_KOLEDAR, "{}");
        try {
            JSONObject obj = new JSONObject(data);
            JSONArray names = obj.names();
            if (names == null) {
                return;
            }
            for (int i = 0; i < names.length(); i++) {
                String key = names.getString(i);
                mealPlan.put(key, obj.optString(key));
            }
        } catch (JSONException e) {
            Toast.makeText(this, "Napaka pri branju koledarja.", Toast.LENGTH_SHORT).show();
        }
    }

    private void saveMealPlan() {
        JSONObject obj = new JSONObject();
        try {
            for (String key : mealPlan.keySet()) {
                obj.put(key, mealPlan.get(key));
            }
        } catch (JSONException ignored) { }
        prefs.edit().putString(KEY_KOLEDAR, obj.toString()).apply();
    }

    private static class Recipe {
        String title;
        String description;
        int prepTime;
        int cookTime;
        int totalTime;
        int calories;
        String ingredients;
        String steps;
        String comment;
        boolean favorite;

        Recipe(String title, String description, int prepTime, int cookTime, int calories,
               String ingredients, String steps, String comment, boolean favorite) {
            this.title = title;
            this.description = description;
            this.prepTime = prepTime;
            this.cookTime = cookTime;
            this.totalTime = prepTime + cookTime;
            this.calories = calories;
            this.ingredients = ingredients;
            this.steps = steps;
            this.comment = comment;
            this.favorite = favorite;
        }

        JSONObject toJson() {
            JSONObject obj = new JSONObject();
            try {
                obj.put("title", title);
                obj.put("description", description);
                obj.put("prepTime", prepTime);
                obj.put("cookTime", cookTime);
                obj.put("calories", calories);
                obj.put("ingredients", ingredients);
                obj.put("steps", steps);
                obj.put("comment", comment);
                obj.put("favorite", favorite);
            } catch (JSONException ignored) { }
            return obj;
        }

        static Recipe fromJson(JSONObject obj) {
            return new Recipe(
                    obj.optString("title"),
                    obj.optString("description"),
                    obj.optInt("prepTime"),
                    obj.optInt("cookTime"),
                    obj.optInt("calories"),
                    obj.optString("ingredients"),
                    obj.optString("steps"),
                    obj.optString("comment"),
                    obj.optBoolean("favorite")
            );
        }
    }

    private static class ShoppingItem {
        String name;
        boolean checked;

        ShoppingItem(String name, boolean checked) {
            this.name = name;
            this.checked = checked;
        }
    }
}
