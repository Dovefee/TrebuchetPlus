package id.dovefee.trebuchetplus;

import android.content.Intent;

public class ScreenshotTile extends BaseActionTile {

    /** Waktu nunggu panel notifikasi nutup sebelum screenshot. Naikin kalau panelnya masih kefoto. */
    static final long SHOT_DELAY_MS = 700;

    @Override
    void doAction() {
        // Nutup panel notifikasi (masih boleh di Android 11; diblokir mulai Android 12)
        sendBroadcast(new Intent(Intent.ACTION_CLOSE_SYSTEM_DIALOGS));
        ActionService.takeScreenshot(SHOT_DELAY_MS);
    }
}
