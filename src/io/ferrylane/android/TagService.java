package io.ferrylane.android;

import android.nfc.cardemulation.HostApduService;
import android.os.Bundle;
import io.ferrylane.core.Tag;

public class TagService extends HostApduService {
    private final Tag tag = new Tag();

    @Override public byte[] processCommandApdu(byte[] apdu, Bundle extras) {
        return tag.process(apdu, TransferService.url);
    }

    @Override public void onDeactivated(int reason) { tag.reset(); }
}
