package es.edu.neonlauncher;

import android.app.Activity;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.List;

/** Cajón con todas las apps instaladas. */
public class DrawerActivity extends Activity {
    private List<ResolveInfo> apps;
    private PackageManager pm;

    int dp(float v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics());
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        pm = getPackageManager();
        apps = Apps.list(this);

        FrameLayout root = new FrameLayout(this);
        root.addView(new NeonBackgroundView(this), new FrameLayout.LayoutParams(-1, -1));
        View scrim = new View(this);
        scrim.setBackgroundColor(0x99000000);
        root.addView(scrim, new FrameLayout.LayoutParams(-1, -1));

        GridView grid = new GridView(this);
        grid.setNumColumns(6);
        grid.setVerticalSpacing(dp(12));
        grid.setPadding(dp(20), dp(20), dp(20), dp(20));
        grid.setClipToPadding(false);
        grid.setAdapter(new BaseAdapter() {
            @Override public int getCount() { return apps.size(); }
            @Override public Object getItem(int p) { return apps.get(p); }
            @Override public long getItemId(int p) { return p; }
            @Override public View getView(int p, View v, ViewGroup parent) {
                LinearLayout cell;
                if (v instanceof LinearLayout) {
                    cell = (LinearLayout) v;
                } else {
                    cell = new LinearLayout(DrawerActivity.this);
                    cell.setOrientation(LinearLayout.VERTICAL);
                    cell.setGravity(Gravity.CENTER_HORIZONTAL);
                    cell.setPadding(dp(4), dp(8), dp(4), dp(8));
                    ImageView iv = new ImageView(DrawerActivity.this);
                    cell.addView(iv, new LinearLayout.LayoutParams(dp(56), dp(56)));
                    TextView tv = new TextView(DrawerActivity.this);
                    tv.setTextColor(0xFFFFFFFF);
                    tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
                    tv.setTypeface(MainActivity.font());
                    tv.setShadowLayer(dp(6), 0, 0, 0xFFFF2D95);
                    tv.setGravity(Gravity.CENTER);
                    tv.setMaxLines(2);
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
                    lp.topMargin = dp(6);
                    cell.addView(tv, lp);
                }
                ResolveInfo r = apps.get(p);
                ((ImageView) cell.getChildAt(0)).setImageDrawable(r.loadIcon(pm));
                ((TextView) cell.getChildAt(1)).setText(r.loadLabel(pm));
                return cell;
            }
        });
        grid.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override public void onItemClick(AdapterView<?> parent, View view, int pos, long id) {
                if (Apps.launch(DrawerActivity.this, apps.get(pos).activityInfo.packageName)) finish();
            }
        });
        root.addView(grid, new FrameLayout.LayoutParams(-1, -1));
        setContentView(root);
    }
}
