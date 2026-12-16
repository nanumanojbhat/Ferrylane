package io.ferrylane.android;

import android.app.PendingIntent;
import android.content.Intent;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

public class SendTile extends TileService {
    @Override public void onStartListening() { paint(TransferService.mode != null); }

    @Override public void onClick() {
        if (TransferService.mode != null) {
            startService(new Intent(this, TransferService.class).setAction(TransferService.STOP));
            paint(false);
            return;
        }
        Intent open = new Intent().setClassName(this, getPackageName() + ".TileStart")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        startActivityAndCollapse(PendingIntent.getActivity(this, 2, open, PendingIntent.FLAG_IMMUTABLE));
    }

    private void paint(boolean on) {
        Tile t = getQsTile();
        if (t == null) return;
        t.setState(on ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
        t.updateTile();
    }
}
