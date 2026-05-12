package com.liftlogic.app.ui;

/**
 * The main screen shows a heading, one optional line under it, and the
 * account avatar above every tab. A tab tells the screen what to write there
 * through this interface. The heading is plain text, never a control.
 */
public interface HeaderHost {

    /**
     * @param title    the heading; empty when the tab's content carries its own heading
     * @param subtitle the line under the heading, or null to hide it
     */
    void setHeader(CharSequence title, CharSequence subtitle);

    /** Switches to another tab, for example from an empty state. */
    void selectTab(int navigationItemId);
}
