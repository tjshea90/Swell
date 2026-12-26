package com.tj.swell;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** The tablet has started, or Swell was updated, while Swell was switched on: go on where it was. */
public final class RestartReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent i) {
        String what = i.getAction();
        boolean ours = Intent.ACTION_BOOT_COMPLETED.equals(what) || Intent.ACTION_MY_PACKAGE_REPLACED.equals(what);
        if (!ours || !Volume.wantedOn(c)) return;
        Card.expect(c, Card.there(c));
        c.startForegroundService(new Intent(c, SwellService.class));
    }
}
