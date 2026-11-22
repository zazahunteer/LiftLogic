package com.liftlogic.app.ui;

import com.liftlogic.app.data.ai.CoachPacket;

/** What one AI request contained, for "Data used" and for checking the answer against it. */
final class SentData {
    CoachPacket.Result packet;
    String recipientLabel;
    String recipientKey;
    long consentTime;
    int historyTurns;
    boolean historySummary;
}
