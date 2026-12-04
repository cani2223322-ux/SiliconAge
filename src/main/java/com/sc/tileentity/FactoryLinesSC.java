package com.sc.tileentity;

/** A plant whose screen lists what it makes (2026-12-04): each line has a switch and an order. */
public interface FactoryLinesSC {

    /** A line's values for the screen (info). */
    int INFO_ON = 0, INFO_STATE = 1, INFO_RATE = 2, INFO_ORDER = 3, INFO_MADE = 4, INFO_LEFT = 5, INFO_LEFT_OF = 6, LINE_INFOS = 7;

    int info(int line, int what);

    void toggleLine(int line);

    /** The order grows or shrinks by `by`; none left - made without end. */
    void changeOrder(int line, int by);
}
