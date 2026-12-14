package com.sc.tileentity;

import java.util.UUID;
import net.minecraft.nbt.NBTTagCompound;

/** The plant owns accepted lots and their finished ingots until ME acknowledges delivery. */
public final class FactoryMEJobsSC {
    public static final int MAX_LOT = 64;
    private static final int LINES = TileEntityFactoryChemAdvSC.LINES;
    private final TileEntityFactorySC plant;
    private String identity = "", member = "";
    private final String[] closed = new String[LINES];
    private final int[] acknowledged = new int[LINES];
    private final String[] ticket = new String[LINES];
    private final int[] target = new int[LINES], made = new int[LINES], sent = new int[LINES];

    FactoryMEJobsSC(TileEntityFactorySC plant) {
        this.plant = plant;
        java.util.Arrays.fill(closed, "");
        java.util.Arrays.fill(ticket, "");
    }
    public static FactoryMEJobsSC of(TileEntityFactoryAdvSC plant) {
        return plant.meJobs;
    }
    public static FactoryMEJobsSC of(TileEntityFactorySC plant) {
        if (plant instanceof TileEntityFactoryAdvSC) return of((TileEntityFactoryAdvSC)plant);
        return ((TileEntityFactoryNodesSC)plant).groupJobs;
    }
    private int limit() { return plant instanceof TileEntityFactoryChemAdvSC ? 64000 : MAX_LOT; }
    void assign(TileEntityFactorySC.Station st, int line, int yield) {
        st.meQuota = 0;
        if (line >= 0) {
            st.meLine = line;
            st.meQuota = quota(line, yield);
        }
    }
    int collect(TileEntityFactorySC.Station st, int line, int amount) {
        if (st.meQuota <= 0 || st.meLine != line) return amount;
        int n = Math.min(amount, st.meQuota);
        finish(line, n);
        st.meQuota -= n;
        return amount - n;
    }
    public String identity() {
        if (identity.isEmpty()) {
            identity = UUID.randomUUID().toString();
            plant.markDirty();
        }
        return identity;
    }
    public String member() {
        return member;
    }
    public boolean bind(String id) {
        if (id.isEmpty() || !member.isEmpty() && !member.equals(id))
            return false;
        member = id;
        plant.markDirty();
        return true;
    }
    public boolean release(String id) {
        if (!member.equals(id))
            return false;
        for (String t : ticket)
            if (!t.isEmpty())
                return false;
        member = "";
        plant.markDirty();
        return true;
    }
    public String ticket(int line) {
        return ticket[line];
    }
    public int closedAmount(int line, String id) {
        return !id.isEmpty() && id.equals(closed[line]) ? acknowledged[line] : 0;
    }
    public int target(int line) {
        return target[line];
    }
    public int produced(int line) {
        return made[line];
    }
    public int delivered(int line) {
        return sent[line];
    }
    public int state(int line) {
        return plant instanceof TileEntityFactoryAdvSC ? ((TileEntityFactoryAdvSC)plant).stateForME(line) : ((TileEntityFactoryNodesSC)plant).groupState(line);
    }
    public int lack(int line) {
        return plant instanceof TileEntityFactoryNodesSC ? ((TileEntityFactoryNodesSC)plant).groupLack(line) : -1;
    }
    public int missingMachine(int line) {
        return plant instanceof TileEntityFactoryAdvSC ? ((TileEntityFactoryAdvSC)plant).lacks(line+1) : ((TileEntityFactoryNodesSC)plant).groupMissing(line);
    }
    public boolean begin(String memberId, int line, String id, int quantity) {
        if (memberId.isEmpty() || !member.equals(memberId) || id.isEmpty() || quantity <= 0 || quantity > limit())
            return false;
        if (id.equals(closed[line]))
            return false;
        if (id.equals(ticket[line]))
            return target[line] == quantity;
        if (!ticket[line].isEmpty() || missingMachine(line) >= 0)
            return false;
        ticket[line] = id;
        target[line] = quantity;
        made[line] = sent[line] = 0;
        plant.markDirty();
        return true;
    }
    boolean needs(int factoryLine) {
        return factoryLine > 0 && made[factoryLine - 1] < target[factoryLine - 1];
    }
    boolean needsMore(int factoryLine) {
        return factoryLine > 0 && quota(factoryLine - 1, 1) > 0;
    }
    int quota(int line, int result) {
        int free = target[line] - made[line];
        for (TileEntityFactorySC.Station st : plant.stations) {
            if (st.job != null && st.meQuota > 0 && st.meLine == line)
                free -= st.meQuota;
        }
        return Math.max(0, Math.min(result, free));
    }
    void finish(int line, int amount) {
        made[line] += amount;
        plant.markDirty();
    }
    /** Cumulative receipts make a replay from a reloaded controller harmless. */
    public boolean acknowledge(int line, String id, int total) {
        if (id.isEmpty() || !id.equals(ticket[line]) || total < sent[line] || total > made[line])
            return false;
        sent[line] = total;
        plant.markDirty();
        return true;
    }
    public boolean close(int line, String id) {
        if (id.isEmpty() || !id.equals(ticket[line]) || sent[line] != target[line])
            return false;
        closed[line] = id;
        acknowledged[line] = sent[line];
        ticket[line] = "";
        made[line] = sent[line] = target[line] = 0;
        plant.markDirty();
        return true;
    }

    /** Cancels an active ME lot immediately (used when an AE2 CPU job or Multicontroller order is canceled). */
    public boolean cancel(String memberId, int line, String id) {
        if (memberId == null || memberId.isEmpty() || !member.equals(memberId) || line < 0 || line >= LINES)
            return false;
        if (id != null && !id.isEmpty() && !ticket[line].isEmpty() && !id.equals(ticket[line]))
            return false;
        for (TileEntityFactorySC.Station st : plant.stations) {
            if (st.meQuota > 0 && st.meLine == line) {
                st.meQuota = 0;
            }
        }
        ticket[line] = "";
        made[line] = sent[line] = target[line] = 0;
        plant.markDirty();
        return true;
    }

    /** Force-releases a plant from a lost/broken gateway, clearing its owner id and any active lots. */
    public void forceRelease() {
        for (TileEntityFactorySC.Station st : plant.stations) {
            if (st.meQuota > 0) {
                st.meQuota = 0;
            }
        }
        for (int l = 0; l < LINES; l++) {
            ticket[l] = "";
            made[l] = sent[l] = target[l] = 0;
        }
        member = "";
        plant.markDirty();
    }
    void write(NBTTagCompound root) {
        NBTTagCompound n = new NBTTagCompound();
        n.setString("Plant", identity);
        n.setString("Member", member);
        for (int l = 0; l < LINES; l++)
            if (!ticket[l].isEmpty()) {
                NBTTagCompound t = new NBTTagCompound();
                t.setString("Ticket", ticket[l]);
                t.setInteger("Goal", target[l]);
                t.setInteger("Made", made[l]);
                t.setInteger("Sent", sent[l]);
                n.setTag("L" + l, t);
            }
        for (int l = 0; l < LINES; l++)
            if (!closed[l].isEmpty()) {
                n.setString("Closed" + l, closed[l]);
                n.setInteger("Acknowledged" + l, acknowledged[l]);
            }
        root.setTag("MEJobs", n);
    }
    void read(NBTTagCompound root) {
        NBTTagCompound n = root.getCompoundTag("MEJobs");
        identity = n.getString("Plant");
        member = n.getString("Member");
        for (int l = 0; l < LINES; l++) {
            closed[l] = n.getString("Closed" + l);
            acknowledged[l] = n.getInteger("Acknowledged" + l);
            NBTTagCompound t = n.getCompoundTag("L" + l);
            ticket[l] = t.getString("Ticket");
            target[l] = Math.max(0, Math.min(limit(), t.getInteger("Goal")));
            made[l] = Math.max(0, Math.min(target[l], t.getInteger("Made")));
            sent[l] = Math.max(0, Math.min(made[l], t.getInteger("Sent")));
        }
    }
}
