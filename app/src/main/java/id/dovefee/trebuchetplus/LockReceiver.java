package id.dovefee.trebuchetplus;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Jalan di proses app TrebuchetPlus. Dipanggil dari launcher waktu double tap di home kosong. */
public class LockReceiver extends BroadcastReceiver {

    static final String ACTION_LOCK = "id.dovefee.trebuchetplus.action.LOCK";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || !ACTION_LOCK.equals(intent.getAction())) return;
        String from = intent.getStringExtra("from");
        AppLog.i("LockReceiver: dari " + from);
        if (!ActionService.lockScreen()) {
            AppLog.i("LockReceiver: gagal, aksesibilitas TrebuchetPlus belum aktif");
        }
    }
}
