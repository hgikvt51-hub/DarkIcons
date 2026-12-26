package com.hgikvt.darkicons;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.drawable.AdaptiveIconDrawable;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.PorterDuff;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * DarkIcons — тёмный лаунчер: все установленные приложения с телефона
 * в чёрно-белых монохромных иконках. Работает для любого приложения,
 * включая только что установленное: список берётся у системы в реальном времени.
 *
 * Важно про Android: обычное приложение НЕ может перекрасить чужие иконки
 * в штатном (стоковом) лаунчере OnePlus/Pixel. Поэтому здесь два рабочих пути:
 *  1) этот экран — тёмный «домашний» список всех приложений (использовать его
 *     как главный экран можно через «Домашнее приложение по умолчанию»);
 *  2) пакет иконок для сторонних лаунчеров (Nova, Niagara, Lawnchair и т.п.)
 *     через appfilter.xml, плюс монохромные themed-иконки Android 13+.
 *  В настройках телефона (Обои и стиль / Значки) нужно включить
 *  «Тематические / монохромные значки» — тогда система сама перекрасит
 *  иконки приложений, у которых есть monochrome-слой, в выбранный оттенок.
 */
public class MainActivity extends Activity {

    private PackageManager pm;
    private final List<AppEntry> allApps = new ArrayList<>();
    private final List<AppEntry> shown = new ArrayList<>();
    private GridView grid;
    private AppAdapter adapter;
    private TextView countView;

    private static class AppEntry {
        String label;
        String pkg;
        String cls;
        Drawable icon;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        pm = getPackageManager();

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.parseColor("#000000"));
        int pad = dp(16);
        root.setPadding(pad, dp(20), pad, dp(8));

        TextView title = new TextView(this);
        title.setText("Тёмные иконки");
        title.setTextColor(Color.WHITE);
        title.setTextSize(26);
        title.setTypeface(title.getTypeface(), android.graphics.Typeface.BOLD);
        root.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText("Приложения телефона — в очень тёмно-сером монохроме. "
                + "Новые приложения появляются после возвращения сюда.");
        subtitle.setTextColor(Color.parseColor("#B8B8BE"));
        subtitle.setTextSize(13);
        subtitle.setPadding(0, dp(4), 0, dp(10));
        root.addView(subtitle);

        // Кнопки-подсказки: открыть настройки темы / значков телефона
        LinearLayout buttons = new LinearLayout(this);
        buttons.setOrientation(LinearLayout.HORIZONTAL);

        Button btnThemed = makeButton("Значки в настройках");
        btnThemed.setOnClickListener(v -> openThemedIconsSettings());
        buttons.addView(btnThemed, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Button btnHome = makeButton("Главный экран по умолчанию");
        btnHome.setOnClickListener(v -> openHomeSettings());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.leftMargin = dp(8);
        buttons.addView(btnHome, lp);
        root.addView(buttons);

        EditText search = new EditText(this);
        search.setHint("Поиск приложения…");
        search.setTextColor(Color.WHITE);
        search.setHintTextColor(Color.parseColor("#8A8A92"));
        search.setTextSize(15);
        search.setPadding(dp(12), dp(10), dp(12), dp(10));
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = dp(12);
        search.setLayoutParams(slp);
        search.setBackgroundColor(Color.parseColor("#151517"));
        root.addView(search);

        countView = new TextView(this);
        countView.setTextColor(Color.parseColor("#8A8A92"));
        countView.setTextSize(12);
        countView.setPadding(0, dp(8), 0, dp(4));
        root.addView(countView);

        grid = new GridView(this);
        grid.setNumColumns(4);
        grid.setVerticalSpacing(dp(14));
        grid.setHorizontalSpacing(dp(8));
        grid.setPadding(0, dp(6), 0, dp(16));
        root.addView(grid, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        TextView foot = new TextView(this);
        foot.setText("Как включить тёмные значки везде:\n"
                + "1) Настройки → Обои и стиль (или «Персонализация») → Значки → "
                + "выбрать «Монохромные / Тематические» и тёмный оттенок.\n"
                + "2) Или поставить этот экран главным: кнопка выше → DarkIcons.\n"
                + "Внутри других приложений и в стандартном лаунчере иконки не меняются.");
        foot.setTextColor(Color.parseColor("#9A9AA2"));
        foot.setTextSize(12);
        foot.setPadding(0, dp(6), 0, dp(10));
        root.addView(foot);

        setContentView(root);

        adapter = new AppAdapter();
        grid.setAdapter(adapter);
        grid.setOnItemClickListener((parent, view, position, id) -> {
            AppEntry e = shown.get(position);
            try {
                Intent i = new Intent(Intent.ACTION_MAIN);
                i.addCategory(Intent.CATEGORY_LAUNCHER);
                i.setComponent(new ComponentName(e.pkg, e.cls));
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(i);
            } catch (Exception ex) {
                Toast.makeText(this, "Не удалось открыть: " + e.label, Toast.LENGTH_SHORT).show();
            }
        });
        grid.setOnItemLongClickListener((parent, view, position, id) -> {
            AppEntry e = shown.get(position);
            try {
                Intent i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
                i.setData(Uri.parse("package:" + e.pkg));
                startActivity(i);
            } catch (Exception ex) {
                Toast.makeText(this, e.pkg, Toast.LENGTH_SHORT).show();
            }
            return true;
        });

        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { filter(s.toString()); }
            @Override public void afterTextChanged(Editable s) {}
        });

    }

    @Override protected void onResume() {
        super.onResume();
        if (adapter != null) loadAppsAsync();
    }

    private Button makeButton(String text) {
        Button b = new Button(this);
        b.setText(text);
        b.setTextColor(Color.BLACK);
        b.setTextSize(13);
        b.setAllCaps(false);
        b.setBackgroundColor(Color.WHITE);
        return b;
    }

    private void openThemedIconsSettings() {
        // Разные OEM открывают настройки значков по-разному; пробуем цепочку.
        String[] actions = {
                "android.settings.WALLPAPER_SETTINGS",
                "android.settings.DISPLAY_SETTINGS",
                Settings.ACTION_SETTINGS
        };
        for (String action : actions) {
            try {
                Intent i = new Intent(action);
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(i);
                return;
            } catch (Exception ignored) {}
        }
        Toast.makeText(this, "Откройте вручную: Настройки → Обои и стиль → Значки", Toast.LENGTH_LONG).show();
    }

    private void openHomeSettings() {
        try {
            Intent i = new Intent(Settings.ACTION_HOME_SETTINGS);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (Exception e) {
            // Запасной путь: роль домашнего приложения (Android 10+)
            try {
                if (android.os.Build.VERSION.SDK_INT < 29) throw new Exception("No role manager");
                android.app.role.RoleManager manager = (android.app.role.RoleManager) getSystemService(ROLE_SERVICE);
                if (manager == null || !manager.isRoleAvailable(android.app.role.RoleManager.ROLE_HOME)) throw new Exception("No home role");
                Intent i = manager.createRequestRoleIntent(android.app.role.RoleManager.ROLE_HOME);
                startActivityForResult(i, 42);
            } catch (Exception ex) {
                Toast.makeText(this, "Откройте: Настройки → Приложения → Приложения по умолчанию → Главный экран", Toast.LENGTH_LONG).show();
            }
        }
    }

    private void loadAppsAsync() {
        countView.setText("Загружаю приложения…");
        new Thread(() -> {
            List<AppEntry> list = loadInstalledApps();
            runOnUiThread(() -> {
                synchronized (allApps) {
                    allApps.clear();
                    allApps.addAll(list);
                }
                filter("");
            });
        }).start();
    }

    private List<AppEntry> loadInstalledApps() {
        List<AppEntry> out = new ArrayList<>();
        Intent mainIntent = new Intent(Intent.ACTION_MAIN, null);
        mainIntent.addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> resolved = pm.queryIntentActivities(mainIntent, 0);
        for (ResolveInfo ri : resolved) {
            AppEntry e = new AppEntry();
            e.pkg = ri.activityInfo.packageName;
            e.cls = ri.activityInfo.name;
            e.label = ri.loadLabel(pm).toString();
            e.icon = monochrome(ri.loadIcon(pm));
            out.add(e);
        }
        // Системные/скрытые без launcher-intent не добавляем: они не запускаются тапом.
        Collections.sort(out, Comparator.comparing(a -> a.label, String.CASE_INSENSITIVE_ORDER));
        return out;
    }

    /**
     * Превращает иконку приложения в тёмный монохром: чёрный круглый фон,
     * силуэт исходной иконки — белый. Для adaptive-иконок берём foreground-слой.
     */
    private Drawable monochrome(Drawable original) {
        if (original == null) return new ColorDrawable(Color.parseColor("#1A1A1C"));
        try {
            int size = dp(56);
            android.graphics.Bitmap bmp = android.graphics.Bitmap.createBitmap(size, size, android.graphics.Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(bmp);
            Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            bgPaint.setColor(Color.parseColor("#000000"));
            canvas.drawCircle(size / 2f, size / 2f, size / 2f, bgPaint);
            android.graphics.Bitmap layer = android.graphics.Bitmap.createBitmap(size, size, android.graphics.Bitmap.Config.ARGB_8888);
            Canvas image = new Canvas(layer);
            int pad = dp(5);
            original.setBounds(pad, pad, size - pad, size - pad);
            original.draw(image);
            // Very dark icons: grayscale compressed into a dark range
            // (about #1C1C1C .. #757575) so shapes stay readable on black.
            android.graphics.ColorMatrix grayscale = new android.graphics.ColorMatrix(new float[] {
                    0.105f, 0.205f, 0.040f, 0f, 28f,
                    0.105f, 0.205f, 0.040f, 0f, 28f,
                    0.105f, 0.205f, 0.040f, 0f, 28f,
                    0f, 0f, 0f, 1f, 0f
            });
            Paint grayPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
            grayPaint.setColorFilter(new android.graphics.ColorMatrixColorFilter(grayscale));
            canvas.drawBitmap(layer, 0, 0, grayPaint);
            return new BitmapDrawable(getResources(), bmp);
        } catch (Exception e) {
            return original;
        }
    }

    private void filter(String q) {
        String query = q.trim().toLowerCase();
        synchronized (allApps) {
            shown.clear();
            for (AppEntry e : allApps) {
                if (query.isEmpty()
                        || e.label.toLowerCase().contains(query)
                        || e.pkg.toLowerCase().contains(query)) {
                    shown.add(e);
                }
            }
        }
        countView.setText("Приложений: " + shown.size() + "  •  тап — открыть, долгое нажатие — о приложении");
        if (adapter != null) adapter.notifyDataSetChanged();
    }

    private class AppAdapter extends BaseAdapter {
        @Override public int getCount() { return shown.size(); }
        @Override public Object getItem(int p) { return shown.get(p); }
        @Override public long getItemId(int p) { return p; }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            AppEntry e = shown.get(position);
            LinearLayout cell;
            ImageView iconView;
            TextView labelView;
            if (convertView == null) {
                cell = new LinearLayout(MainActivity.this);
                cell.setOrientation(LinearLayout.VERTICAL);
                cell.setGravity(Gravity.CENTER_HORIZONTAL);
                cell.setPadding(dp(4), dp(4), dp(4), dp(2));

                iconView = new ImageView(MainActivity.this);
                int is = dp(56);
                iconView.setLayoutParams(new LinearLayout.LayoutParams(is, is));
                iconView.setScaleType(ImageView.ScaleType.FIT_CENTER);
                cell.addView(iconView);

                labelView = new TextView(MainActivity.this);
                labelView.setTextColor(Color.parseColor("#E8E8EA"));
                labelView.setTextSize(11);
                labelView.setGravity(Gravity.CENTER);
                labelView.setMaxLines(1);
                labelView.setEllipsize(android.text.TextUtils.TruncateAt.END);
                labelView.setPadding(0, dp(4), 0, 0);
                cell.addView(labelView);

                cell.setTag(new ViewHolder(iconView, labelView));
            } else {
                cell = (LinearLayout) convertView;
            }
            ViewHolder h = (ViewHolder) cell.getTag();
            h.icon.setImageDrawable(e.icon);
            h.label.setText(e.label);
            return cell;
        }
    }

    private static class ViewHolder {
        final ImageView icon;
        final TextView label;
        ViewHolder(ImageView i, TextView l) { icon = i; label = l; }
    }

    private int dp(int v) {
        float density = getResources().getDisplayMetrics().density;
        return Math.round(v * density);
    }
}
