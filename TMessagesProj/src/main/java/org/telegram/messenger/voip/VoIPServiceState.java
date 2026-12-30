package org.telegram.messenger.voip;

import org.telegram.tlgen.*;

import java.util.ArrayList;

public interface VoIPServiceState {

    public TLGen_User getUser();
    public boolean isOutgoing();
    public int getCallState();
    public TLGen_PhoneCall getPrivateCall();
    public boolean isCallingVideo();

    public default long getCallDuration() {
        return 0;
    }

    public void acceptIncomingCall();
    public void declineIncomingCall();
    public void stopRinging();

    public boolean isConference();
    public TLGen_GroupCall getGroupCall();
    public ArrayList<TLGen_GroupCallParticipant> getGroupParticipants();

}
