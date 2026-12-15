package id.dovefee.trebuchetplus;

import android.content.Intent;
import android.provider.Settings;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;
import android.widget.Toast;

/** Tile "sekali tap = satu aksi". Kalau aksesibilitas belum aktif, tap = buka Settings Aksesibilitas. */
abstract class BaseActionTile extends TileService {

    abstract void doAction();

    @Override
    public void onTileAdded() {
        refresh();
    }

    @Override
    public void onStartListening() {
        refresh();
    }

    private void refresh() {
        Tile t = getQsTile();
        if (t == null) return;
        t.setState(Tile.STATE_INACTIVE);
        t.setSubtitle(ActionService.isReady() ? null : getString(R.string.tile_need_a11y));
        t.updateTile();
    }

    @Override
    public void onClick() {
        if (!ActionService.isReady()) {
            AppLog.i(getClass().getSimpleName() + ": aksesibilitas belum aktif -> buka Settings");
            Toast.makeText(this, R.string.toast_need_a11y, Toast.LENGTH_LONG).show();
            Intent i = new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivityAndCollapse(i);
            return;
        }
        AppLog.i(getClass().getSimpleName() + ": tap");
        doAction();
    }
}
