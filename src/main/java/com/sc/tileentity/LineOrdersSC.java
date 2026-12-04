package com.sc.tileentity;

import net.minecraft.nbt.NBTTagCompound;

/** The improved plants' lines: which are on, how many of each are ordered (0 - without end) and made of the order. */
final class LineOrdersSC {

    private static final int MOST = 9984;

    final boolean[] on;
    final int[] order, made;

    LineOrdersSC(boolean... on) {
        this.on = on;
        order = new int[on.length];
        made = new int[on.length];
    }

    /** It has an order and the order is done. */
    boolean done(int l) {
        return order[l] > 0 && made[l] >= order[l];
    }

    /** `n` more are made. @return the order is done with them */
    boolean add(int l, int n) {
        if (order[l] == 0 || done(l)) {
            made[l] += order[l] > 0 ? n : 0;
            return false;
        }
        made[l] += n;
        return done(l);
    }

    /** @return false - there is no such line */
    boolean toggle(int l) {
        if (l < 0 || l >= on.length) {
            return false;
        }
        if (done(l)) {                                           // a done order is taken off with the switch
            order[l] = 0;
            made[l] = 0;
        }
        on[l] = !on[l];
        return true;
    }

    /** The order grows or shrinks by `by`; none left - made without end. @return false - there is no such line */
    boolean change(int l, int by) {
        if (l < 0 || l >= on.length) {
            return false;
        }
        order[l] = Math.max(0, Math.min(MOST, order[l] + by));
        made[l] = order[l] == 0 ? 0 : made[l];
        return true;
    }

    void read(NBTTagCompound t) {
        int[] o = t.getIntArray("order"), m = t.getIntArray("made");
        for (int l = 0; l < on.length; l++) {
            on[l] = (t.getInteger("on") >> l & 1) != 0;
            order[l] = l < o.length ? Math.max(0, Math.min(MOST, o[l])) : 0;
            made[l] = l < m.length ? m[l] : 0;
        }
    }

    void write(NBTTagCompound t) {
        int bits = 0;
        for (int l = 0; l < on.length; l++) {
            bits |= on[l] ? 1 << l : 0;
        }
        t.setInteger("on", bits);
        t.setIntArray("order", order.clone());
        t.setIntArray("made", made.clone());
    }
}
