package org.telegram.messenger.utils.tlutils;

import org.telegram.tlgen.*;

public class TLPeerHelper {
    private TLPeerHelper() {

    }

    public static TLGen_Peer ofUser(long userId) {
        final TLGen_Peer_peerUser peer = new TLGen_Peer_peerUser();
        peer.user_id = userId;
        return peer;
    }
}
