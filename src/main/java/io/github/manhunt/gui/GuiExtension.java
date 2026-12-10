package io.github.manhunt.gui;

/** Lets optional modules (such as debug) add buttons to the main menu. */
public interface GuiExtension {

    void contribute(Menu mainMenu);
}
