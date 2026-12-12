package com.sc.compat;

import java.util.List;

import com.sc.conduit.ConduitKind;
import com.sc.energy.Tier;
import com.sc.energy.TileEntityEnergyBase;
import com.sc.manual.Lang;
import com.sc.tileentity.TileEntityConduitBundleSC;
import com.sc.tileentity.TileEntityEnergyStorageSC;
import com.sc.tileentity.TileEntityMachineSC;
import com.sc.tileentity.TileEntityTransformerSC;

import mcp.mobius.waila.api.IWailaConfigHandler;
import mcp.mobius.waila.api.IWailaDataAccessor;
import mcp.mobius.waila.api.IWailaDataProvider;
import mcp.mobius.waila.api.IWailaRegistrar;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;

/**
 * WAILA tooltip lines for the mod's blocks: stored energy and voltage tier of everything with an
 * energy buffer (machines, generators, storages, transformers, the field generator), a machine's
 * work and upgrades, and what a conduit bundle carries. The numbers come from the server (the
 * client copy of a tile's energy is never updated outside its GUI). Only loaded when WAILA is
 * present - it finds us through the IMC message SCMod.init sends.
 */
public class WailaSC implements IWailaDataProvider {

    /** Called by WAILA (IMC "register"). */
    public static void callbackRegister(IWailaRegistrar registrar) {
        WailaSC provider = new WailaSC();
        registrar.registerBodyProvider(provider, TileEntityEnergyBase.class);
        registrar.registerNBTProvider(provider, TileEntityEnergyBase.class);
        registrar.registerBodyProvider(provider, TileEntityConduitBundleSC.class);
        registrar.registerNBTProvider(provider, TileEntityConduitBundleSC.class);
        registrar.registerBodyProvider(provider, com.sc.tileentity.TileEntityTankSC.class);
        registrar.registerNBTProvider(provider, com.sc.tileentity.TileEntityTankSC.class);
        registrar.registerBodyProvider(provider, com.sc.tileentity.TileEntityGravStabiliserSC.class);
        registrar.registerNBTProvider(provider, com.sc.tileentity.TileEntityGravStabiliserSC.class);
        for (Class<?> c : new Class<?>[]{com.sc.tileentity.TileEntityBridgeControllerSC.class, com.sc.tileentity.TileEntityBridgeCapacitorSC.class,
                com.sc.tileentity.TileEntityBridgeGasPortSC.class, com.sc.tileentity.TileEntityBridgeVortexSC.class}) {
            registrar.registerBodyProvider(provider, c);
            registrar.registerNBTProvider(provider, c);
        }
        for (Class<?> c : new Class<?>[]{com.sc.tileentity.TileEntityEnergyBankSC.class, com.sc.tileentity.TileEntityDataPortSC.class}) {
            registrar.registerBodyProvider(provider, c);              // СТ-3: the bank's controller; ГН-2: the Data Port
            registrar.registerNBTProvider(provider, c);
        }
        WailaEntitySC.register(registrar);                          // Подложка Ф3: the Substrate's creatures (ПИ-1)
    }

    @Override
    public ItemStack getWailaStack(IWailaDataAccessor accessor, IWailaConfigHandler config) {
        return null;
    }

    @Override
    public List<String> getWailaHead(ItemStack stack, List<String> tip, IWailaDataAccessor accessor, IWailaConfigHandler config) {
        return tip;
    }

    @Override
    public List<String> getWailaBody(ItemStack stack, List<String> tip, IWailaDataAccessor accessor, IWailaConfigHandler config) {
        NBTTagCompound t = accessor.getNBTData();
        if (t == null) {
            return tip;
        }
        if (t.hasKey("scSettleSize")) {                            // ПП-6: the settlement core - its dome, not a field
            com.sc.settle.SettlementSizeSC[] sizes = com.sc.settle.SettlementSizeSC.values();
            int size = t.getInteger("scSettleSize");
            if (size < 0 || size >= sizes.length) {
                tip.add(Lang.tr("sc.waila.settle.none"));
            } else {
                String name = new net.minecraft.util.ChatComponentTranslation("sc.settle.name",
                        com.sc.settle.npc.NpcNamesSC.name(t.getInteger("scSettleName"))).getUnformattedText();
                tip.add(Lang.tr("sc.waila.settle.core", name, Lang.tr(sizes[size].langKey())));
            }
            return tip;
        }
        if (t.hasKey("scBankEu")) {                                  // СТ-3: the Energy Bank's controller - the screen's lines
            int size = t.getInteger("scBankSize");
            if (size > 0) {
                tip.add(Lang.tr("sc.gui.bank.charge", num(t.getLong("scBankEu")), num(t.getLong("scBankCap"))));
                tip.add(Lang.tr("sc.gui.bank.size", size, size, size));
            } else {
                if (t.getLong("scBankEu") > 0) {
                    tip.add(Lang.tr("sc.tooltip.energyBank.stored", num(t.getLong("scBankEu"))));
                }
                int r = t.getInteger("scBankBad");
                String why = r > 0 && r < com.sc.energy.EnergyBankMathSC.REASON_KEYS.length
                        ? Lang.tr("sc.gui.bank.reason." + com.sc.energy.EnergyBankMathSC.REASON_KEYS[r]) : "?";
                int[] at = t.getIntArray("scBankBadAt");
                tip.add("§c" + (at.length == 3 ? Lang.tr("sc.gui.bank.unformed", why, at[0], at[1], at[2])
                        : Lang.tr("sc.gui.bank.unformed", why, "?", "?", "?")));
            }
        }
        if (t.hasKey("scBankOut")) {                                 // СТ-3: a bank port's mode
            tip.add(Lang.tr(t.getBoolean("scBankOut") ? "sc.bank.port.out" : "sc.bank.port.in"));
        }
        if (t.hasKey("scDpMode")) {                                  // ГН-2: the Data Port - its mode, its reactor, the signal
            String mode = Lang.tr(t.getInteger("scDpMode") == com.sc.tileentity.TileEntityDataPortSC.PERMIT
                    ? "sc.dataport.name.permit" : "sc.dataport.name.stop");
            int[] at = t.getIntArray("scDpAt");
            tip.add(Lang.tr("sc.dataport.info", mode, at.length == 3 ? Lang.tr("sc.dataport.info.at", at[0], at[1], at[2])
                    : Lang.tr("sc.dataport.info.nowhere")));
            tip.add(Lang.tr(t.getBoolean("scDpPower") ? "sc.waila.dataport.signal.on" : "sc.waila.dataport.signal.off"));
            return tip;
        }
        if (t.hasKey("scIgnition")) {
            // an unlit fusion reactor: what counts is how far its ignition charge has got, not the buffer
            tip.add(Lang.tr("sc.waila.ignition", String.valueOf(t.getLong("scIgnition")), String.valueOf(t.getLong("scIgnitionMax"))));
        } else if (t.hasKey("scEnergy")) {                         // a field node: its master's buffer (its own stays empty)
            tip.add(Lang.tr(t.getBoolean("scFieldMasterE") ? "sc.waila.field.energy" : "sc.waila.energy", t.getInteger("scEnergy"), t.getInteger("scMax")));
        }
        if (t.hasKey("scEnergy")) {
            Tier in = tier(t.getInteger("scIn"));
            Tier out = tier(t.getInteger("scOut"));
            if (t.getBoolean("scTransformer")) {
                tip.add(Lang.tr(t.getBoolean("scStepUp") ? "sc.waila.stepup" : "sc.waila.stepdown"));
                tip.add(Lang.tr("sc.waila.tierinout", in.name(), in.getVoltage(), out.name(), out.getVoltage()));
            } else if (t.getBoolean("scSource") && !t.getBoolean("scSink")) {
                if (t.hasKey("scGen")) {
                    tip.add(Lang.tr("sc.waila.gen", t.getInteger("scGen")));
                }
                tip.add(Lang.tr("sc.waila.tierout", out.name(), out.getVoltage()));
                if (t.hasKey("scTokSv") && !t.getBoolean("scTokSv")) {
                    tip.add(Lang.tr("sc.waila.tok.nosv"));                // a Tokamak XV kept at XV: nothing beside it takes SV
                }
            } else {
                tip.add(Lang.tr("sc.waila.tier", in.name(), in.getVoltage()));
            }
        }
        if (t.hasKey("scFlow")) {
            int flow = t.getInteger("scFlow");
            tip.add(Lang.tr("sc.waila.flow", (flow > 0 ? "+" : "") + flow));
        }
        if (t.hasKey("scConvPair")) {                                  // the Energy Converter: the other buffer, the pair, the flow
            com.sc.energy.ForeignEnergySC.Kind k = com.sc.energy.ForeignEnergySC.Kind.byOrdinal(t.getInteger("scConvPair"));
            if (k == null) {
                tip.add(Lang.tr("sc.waila.conv.nopair"));
            } else {
                tip.add(Lang.tr("sc.waila.conv.buffer", k.unit, String.valueOf(Math.round(t.getDouble("scConvX"))),
                        String.valueOf(Math.round(t.getDouble("scConvXMax")))));
                tip.add(Lang.tr("sc.waila.conv.pair", "EU-" + k.unit, Lang.tr("sc.waila.conv.dir." + t.getInteger("scConvDir"), k.unit)));
                int eu = t.getInteger("scConvEu"), x = Math.abs(t.getInteger("scConvXf"));
                tip.add(eu > 0 ? Lang.tr("sc.waila.conv.flow", eu + " EU/t", x + " " + k.unit + "/t")
                        : eu < 0 ? Lang.tr("sc.waila.conv.flow", x + " " + k.unit + "/t", -eu + " EU/t") : Lang.tr("sc.waila.conv.idle"));
                if (t.getBoolean("scConvBlocked")) {
                    tip.add("§c" + Lang.tr("sc.waila.conv.blocked"));
                }
            }
        }
        if (t.hasKey("scOutFaces")) {                                  // a storage with Output Splitters
            tip.add(Lang.tr("sc.waila.outputs", t.getInteger("scOutFaces"), t.getInteger("scOutTotal")));
        }
        if (t.hasKey("scStatus")) {
            tip.add(com.sc.machine.MachineStatus.byOrdinal(t.getInteger("scStatus")).localized());
            int ticks = t.getInteger("scTicks");
            if (ticks > 0) {
                tip.add(Lang.tr("sc.waila.progress", t.getInteger("scProgress") * 100 / ticks));
            }
            tip.add(Lang.tr("sc.waila.usage", t.getInteger("scUsage")));
            if (t.getInteger("scUpgrades") > 0) {
                tip.add(Lang.tr("sc.waila.upgrades", t.getInteger("scUpgrades")));
            }
        }
        if (t.hasKey("scCompLiquid")) {                              // the Matter Compressor: its mode, its singular matter
            tip.add(Lang.tr(t.getBoolean("scCompLiquid") ? "sc.waila.comp.liquid" : "sc.waila.comp.capsules"));
            if (t.getInteger("scCompSm") > 0) {
                tip.add(Lang.tr("sc.waila.sm", t.getInteger("scCompSm"), t.getInteger("scCompSmCap")));
            }
        }
        if (t.hasKey("scCable")) {
            int c = t.getInteger("scCable");
            if (c >= 0 && c < com.sc.energy.CableType.values().length) {   // a newer server's cable on an older client: skip
                com.sc.energy.CableType type = com.sc.energy.CableType.values()[c];
                tip.add(Lang.tr("sc.waila.cable", type.tier.name(), type.tier.getVoltage(), type.maxThroughput(), type.maxAmps));
                if (t.getBoolean("scCableNoAmps")) {                      // ЭН-1: the server's IC2 checks only the voltage
                    tip.add(Lang.tr("sc.cable.ic2.nocurrent"));
                }
            }
            net.minecraftforge.fluids.Fluid fluid = t.hasKey("scFluid") ? FluidRegistry.getFluid(t.getString("scFluid")) : null;
            if (fluid != null) {
                FluidStack inPipe = new FluidStack(fluid, t.getInteger("scFluidAmount"));
                tip.add(Lang.tr("sc.waila.fluid", inPipe.getLocalizedName(), inPipe.amount, t.getInteger("scFluidCap")));
            }
        }
        if (t.hasKey("scPipe")) {                                       // ЭН-8: which pipe, the tube, the modes on the side looked at
            int p = t.getInteger("scPipe");
            if (p >= 0 && p < com.sc.util.PipeType.values().length) {
                com.sc.util.PipeType pt = com.sc.util.PipeType.values()[p];
                tip.add(Lang.tr("sc.waila.pipe", Lang.tr("tile.siliconage.pipeSC." + pt.name().toLowerCase(java.util.Locale.ROOT) + ".name"),
                        pt.throughput));
            }
            if (t.getBoolean("scTube")) {
                tip.add(Lang.tr("sc.waila.tube"));
            }
            if (t.hasKey("scMeColor") && t.getInteger("scMeColor") >= 0) {
                com.sc.conduit.MeConduitBridgeSC bridge = com.sc.conduit.MeConduitBridgeSC.get();
                String col = bridge == null ? "" : bridge.colorLabel(t.getInteger("scMeColor"));
                if (t.getBoolean("scMePow")) {
                    tip.add(Lang.tr("sc.waila.me.online", col, t.getInteger("scMeCh"), com.sc.conduit.MeConduitBridgeSC.MAX_CHANNELS));
                } else {
                    tip.add(Lang.tr("sc.waila.me.offline", col));
                }
            }
            net.minecraftforge.common.util.ForgeDirection side = accessor.getSide();
            if (side != null && side != net.minecraftforge.common.util.ForgeDirection.UNKNOWN) {
                for (ConduitKind kind : ConduitKind.values()) {
                    int[] modes = t.getIntArray("scCm" + kind.ordinal());
                    int v = modes.length == 6 ? modes[side.ordinal()] : -1;
                    if (v >= 0) {
                        String k = kind.name().toLowerCase(java.util.Locale.ROOT);
                        tip.add(Lang.tr("sc.conduit.mode", Lang.tr("sc.conduit.kind." + k), Lang.tr("sc.side." + side.name().toLowerCase(java.util.Locale.ROOT)),
                                Lang.tr("sc.conduit.mode." + com.sc.conduit.ConduitMode.of(v & 15).menuKey(kind, (v & 16) != 0))));
                    }
                }
            }
        }
        if (t.hasKey("scQuarrySt")) {                                   // КР-11: the quarry / the Exo rig
            com.sc.tileentity.TileEntityQuarrySC.Status[] all = com.sc.tileentity.TileEntityQuarrySC.Status.values();
            com.sc.tileentity.TileEntityQuarrySC.Status s = all[Math.max(0, Math.min(all.length - 1, t.getInteger("scQuarrySt")))];
            boolean exo = t.getBoolean("scQuarryExo");
            tip.add(exo && s == com.sc.tileentity.TileEntityQuarrySC.Status.NO_AREA ? Lang.tr("sc.quarry.status.exo_nothing")
                    : Lang.tr("sc.quarry.status." + s.name().toLowerCase(java.util.Locale.ROOT)));
            if (exo) {
                tip.add(Lang.tr("sc.waila.quarry.hauls", String.format(java.util.Locale.ROOT, "%.2f", t.getDouble("scQuarryHauls"))));
            } else if (t.hasKey("scQuarryLayer")) {
                tip.add(Lang.tr("sc.waila.quarry.layer", t.getInteger("scQuarryLayer"), t.getInteger("scQuarryBottom")));
            }
            if (t.getString("scOwner").length() > 0) {
                tip.add(Lang.tr("sc.waila.owner", t.getString("scOwner")));
            }
        }
        if (t.hasKey("scFieldRole")) {                                  // ПЛ-6: the field generator
            if (t.getBoolean("scFieldMaster")) {
                tip.add(Lang.tr("sc.waila.field.master"));
            } else if (t.hasKey("scFieldMX")) {
                tip.add(Lang.tr("sc.waila.field.node", t.getInteger("scFieldMX"), t.getInteger("scFieldMY"), t.getInteger("scFieldMZ")));
            } else {
                tip.add(Lang.tr("sc.waila.field.node.nomaster"));
            }
            if (t.hasKey("scFieldSt")) {
                tip.add(Lang.tr("sc.waila.field.state." + t.getInteger("scFieldSt")));
                com.sc.energy.FieldMode[] modes = com.sc.energy.FieldMode.values();
                com.sc.energy.FieldMode m = modes[Math.max(0, Math.min(modes.length - 1, t.getInteger("scFieldMode")))];
                tip.add(Lang.tr("sc.waila.field.shape", Lang.trOr("sc.field.mode." + m.name().toLowerCase(java.util.Locale.ROOT), m.name()),
                        t.getInteger("scFieldNodes")));
            }
            if (t.getString("scOwner").length() > 0) {
                tip.add(Lang.tr("sc.waila.owner", t.getString("scOwner")));
            }
        }
        if (t.hasKey("scWlKind")) {
            wireless(t, tip);
        }
        if (t.hasKey("scStationSt")) {                               // the Armour Service Station
            tip.add(Lang.tr("sc.armorStation.status." + t.getInteger("scStationSt")));
            tip.add(Lang.tr("sc.waila.armorStation", t.getInteger("scStationGas"), t.getInteger("scStationCap"), t.getInteger("scStationPieces")));
            if (t.getInteger("scStationModules") > 0) {             // the input tier is the line above (scIn)
                tip.add(Lang.tr("sc.waila.upgrades", t.getInteger("scStationModules")));
            }
            NBTTagCompound tanks = t.getCompoundTag("scStationTanks");        // the inner tanks, only those with gas
            for (com.sc.util.ArmorGasSC.Gas g : com.sc.util.ArmorGasSC.Gas.values()) {
                if (tanks.getInteger(g.key()) > 0) {
                    int cap = t.getCompoundTag("scStationTankCaps").hasKey(g.key()) ? t.getCompoundTag("scStationTankCaps").getInteger(g.key())
                            : t.getInteger("scStationTankCap");
                    tip.add(Lang.tr("sc.waila.armorStation.tank", Lang.tr("sc.armorStation.gas." + g.key()), tanks.getInteger(g.key()), cap));
                }
            }
        }
        if (t.hasKey("scSingProc")) {                                // the Singular station: its process and speed
            int k = t.getInteger("scSingProc");
            if (k > 0) {
                tip.add(Lang.tr("sc.waila.singStation.proc." + (k - 1), t.getInteger("scSingPct"),
                        com.sc.tileentity.TileEntitySingularStationSC.timeText(t.getInteger("scSingLeft"))));
                if (t.getBoolean("scSingPaused")) {
                    tip.add(Lang.tr("sc.waila.singStation.paused"));
                }
            } else {
                tip.add(Lang.tr("sc.waila.singStation.idle"));
            }
            tip.add(Lang.tr("sc.waila.singStation.speed", t.getInteger("scSingStab"), com.sc.util.SingularStationMath.MAX_STABILISERS,
                    Lang.tr(t.getBoolean("scSingRes") ? "sc.singStation.yes" : "sc.singStation.no")));
        }
        if (t.hasKey("scStabLinked")) {                              // a Gravitational Stabiliser
            tip.add(Lang.tr(!t.getBoolean("scStabLinked") ? "sc.waila.gravStabiliser.none"
                    : t.getBoolean("scStabWork") ? "sc.waila.gravStabiliser.work" : "sc.waila.gravStabiliser.linked"));
        }
        if (t.hasKey("scShowerSt")) {
            tip.add(Lang.tr("sc.shower.status." + t.getInteger("scShowerSt")));
            tip.add(Lang.tr("sc.waila.shower", t.getInteger("scShowerWater"), com.sc.tileentity.TileEntityShowerSC.TANK,
                    t.getInteger("scShowerPlayers")));
        }
        if (t.hasKey("scSingPhase")) {                                // the Singular Reactor: its hole
            int ph = t.getInteger("scSingPhase");
            tip.add(Lang.tr("sc.waila.sing.phase." + ph));
            if (ph == com.sc.tileentity.SingularReactorSC.PHASE_RUN || ph == com.sc.tileentity.SingularReactorSC.PHASE_DRAIN) {
                tip.add(Lang.tr("sc.waila.sing.hole", String.format(java.util.Locale.ROOT, "%.1f", t.getInteger("scSingMass") / 10F).replace('.', ','),
                        t.getInteger("scSingCont")));
                tip.add(Lang.tr("sc.waila.sing.power", t.getInteger("scSingOut")));
            } else if (ph == com.sc.tileentity.SingularReactorSC.PHASE_IDLE && t.getInteger("scSingEvent") > 0) {
                tip.add(Lang.tr("sc.waila.sing.event." + t.getInteger("scSingEvent")));
            } else if (ph == com.sc.tileentity.SingularReactorSC.PHASE_IDLE) {
                tip.add(Lang.tr(t.getBoolean("scSingReady") ? "sc.waila.sing.ready" : "sc.waila.sing.notready"));
            }
            if (ph == com.sc.tileentity.SingularReactorSC.PHASE_RUN || t.getInteger("scSingSm") > 0) {   // СМ2: the by-product
                tip.add(Lang.tr("sc.waila.sm", t.getInteger("scSingSm"), com.sc.tileentity.SingularReactorSC.SM_TANK));
                if (t.hasKey("scSingSmPorts") && t.getInteger("scSingSmPorts") == 0) {     // МК-5: the by-product has nowhere to go
                    tip.add("§e" + Lang.tr("sc.waila.sing.smport"));
                }
            }
        }
        if (t.hasKey("scBig")) {
            tip.add(t.getInteger("scBig") == 2 ? Lang.tr("sc.waila.tok.big", String.valueOf(t.getInteger("scStab")))
                    : Lang.tr("sc.waila.tok.ready"));
        }
        if (t.hasKey("scRad")) {
            float rad = t.getFloat("scRad");
            tip.add(t.getBoolean("scRadShield") ? Lang.tr("sc.waila.rad.shielded")
                    : rad > 0 ? Lang.tr("sc.waila.rad", com.sc.radiation.RadiationSC.fmt(rad), t.getInteger("scRadR"))
                    : Lang.tr("sc.waila.rad.none"));
        }
        if (t.hasKey("scOff")) {
            tip.add(Lang.tr("sc.waila.off"));
        }
        if (t.hasKey("scTankCap")) {
            net.minecraftforge.fluids.Fluid tf = t.hasKey("scTankFluid") ? FluidRegistry.getFluid(t.getString("scTankFluid")) : null;
            if (tf == null) {
                tip.add(Lang.tr("sc.tank.tooltip.empty", t.getInteger("scTankCap")));
            } else {
                FluidStack inTank = new FluidStack(tf, t.getInteger("scTankAmount"));
                tip.add(Lang.tr(tf.isGaseous(inTank) ? "sc.tank.tooltip.gas" : "sc.tank.tooltip.fluid",
                        inTank.getLocalizedName(), inTank.amount, t.getInteger("scTankCap")));
            }
            if (t.getBoolean("scTankOut")) {
                tip.add(Lang.tr("sc.tank.output.on"));
            }
        }
        if (t.hasKey("scBridge")) {                                    // the bridge's blocks: their lines, built on the server
            net.minecraft.nbt.NBTTagList l = t.getTagList("scBridge", 10);
            for (int i = 0; i < l.tagCount(); i++) {
                tip.add(com.sc.bridge.BridgeMsgSC.read(l.getCompoundTagAt(i)).text());
            }
        }
        return tip;
    }

    @Override
    public List<String> getWailaTail(ItemStack stack, List<String> tip, IWailaDataAccessor accessor, IWailaConfigHandler config) {
        return tip;
    }

    /** Server side: just the numbers the body needs, not the whole tile. */
    @Override
    public NBTTagCompound getNBTData(EntityPlayerMP player, TileEntity te, NBTTagCompound tag, World world, int x, int y, int z) {
        java.util.List<com.sc.bridge.BridgeMsgSC> bridge = com.sc.bridge.BridgeWailaSC.lines(te, player);  // К-1: the far end only for those with access
        if (bridge != null) {
            net.minecraft.nbt.NBTTagList l = new net.minecraft.nbt.NBTTagList();
            for (com.sc.bridge.BridgeMsgSC m : bridge) {
                l.appendTag(m.write());
            }
            tag.setTag("scBridge", l);
        }
        if (te instanceof TileEntityEnergyBase) {
            TileEntityEnergyBase e = (TileEntityEnergyBase) te;
            tag.setInteger("scEnergy", e.getEnergyStored());
            tag.setInteger("scMax", e.getMaxEnergyStored());
            tag.setInteger("scIn", e.inputTier().ordinal());
            tag.setInteger("scOut", e.outputTier().ordinal());
            tag.setBoolean("scSource", e.isEnergySource());
            tag.setBoolean("scSink", e.isEnergySink());
        }
        if (te instanceof com.sc.tileentity.TileEntityGeneratorSC) {
            com.sc.tileentity.TileEntityGeneratorSC g = (com.sc.tileentity.TileEntityGeneratorSC) te;
            tag.setInteger("scGen", g.getLastOutput());                  // what it makes right now - not its tier's voltage
            if (g.getGeneratorType().needsIgnition() && !g.isIgnited()) {
                tag.setLong("scIgnition", g.getIgnitionEU());
                tag.setLong("scIgnitionMax", g.ignitionNeed());
            }
        }
        if (te instanceof TileEntityTransformerSC) {
            tag.setBoolean("scTransformer", true);
            tag.setBoolean("scStepUp", ((TileEntityTransformerSC) te).isStepUp());
        }
        if (te instanceof TileEntityEnergyStorageSC) {
            TileEntityEnergyStorageSC st = (TileEntityEnergyStorageSC) te;
            tag.setInteger("scFlow", st.getFlowPerTick());
            int faces = st.outputFaces().length;
            if (faces > 1) {
                tag.setInteger("scOutFaces", faces);
                tag.setInteger("scOutTotal", st.outputTier().getVoltage() * st.packetsPerTick());
            }
        }
        if (te instanceof com.sc.tileentity.TileEntityEnergyConverterSC) {
            com.sc.tileentity.TileEntityEnergyConverterSC c = (com.sc.tileentity.TileEntityEnergyConverterSC) te;
            tag.setInteger("scConvPair", c.pairKind() == null ? -1 : c.pairKind().ordinal());
            tag.setInteger("scConvDir", c.getDirection());
            tag.setDouble("scConvX", c.getForeign());
            tag.setDouble("scConvXMax", c.foreignCapacity());
            tag.setInteger("scConvEu", c.statConvEu());
            tag.setInteger("scConvXf", c.statConvX());
            tag.setBoolean("scConvBlocked", c.pairKind() != null && !c.pairActive());
        }
        if (te instanceof TileEntityMachineSC) {
            TileEntityMachineSC m = (TileEntityMachineSC) te;
            tag.setInteger("scStatus", m.getStatus().ordinal());
            tag.setInteger("scProgress", m.getProgressTicks());
            tag.setInteger("scTicks", m.getCurrentRecipeTicks());
            tag.setInteger("scUsage", m.effectiveEuPerTick());
            int upgrades = 0;
            for (int i = TileEntityMachineSC.FIRST_UPGRADE_SLOT; i < TileEntityMachineSC.FIRST_UPGRADE_SLOT + TileEntityMachineSC.UPGRADE_SLOTS; i++) {
                ItemStack s = m.getStackInSlot(i);
                upgrades += s == null ? 0 : s.stackSize;
            }
            tag.setInteger("scUpgrades", upgrades);
            if (m.getMachineType().isCompressor()) {
                tag.setBoolean("scCompLiquid", m.isMatterLiquid());
                tag.setInteger("scCompSm", m.getTank(2).getFluidAmount());
                tag.setInteger("scCompSmCap", m.getTank(2).getCapacity());
            }
        }
        if (te instanceof TileEntityConduitBundleSC) {
            TileEntityConduitBundleSC b = (TileEntityConduitBundleSC) te;
            tag.setInteger("scCable", b.has(ConduitKind.CABLE) ? b.getCable().ordinal() : -1);
            if (b.has(ConduitKind.CABLE) && TileEntityConduitBundleSC.ic2CurrentUnchecked()) {
                tag.setBoolean("scCableNoAmps", true);
            }
            FluidStack fluid = b.getFluid();
            if (fluid != null && fluid.amount > 0) {
                tag.setString("scFluid", fluid.getFluid().getName());
                tag.setInteger("scFluidAmount", fluid.amount);
                tag.setInteger("scFluidCap", b.getFluidCapacity());
            }
            tag.setInteger("scPipe", b.has(ConduitKind.PIPE) ? b.getPipe().ordinal() : -1);
            tag.setBoolean("scTube", b.hasTube());
            tag.setInteger("scMeColor", b.getMeColor());
            if (b.has(ConduitKind.ME)) {
                tag.setInteger("scMeCh", b.getMeChannels());
                tag.setBoolean("scMePow", b.isMePowered());
            }
            for (ConduitKind kind : ConduitKind.values()) {                // each side: mode | 16 at a connector, -1 = nothing there
                if (!b.has(kind)) {
                    continue;
                }
                int[] modes = new int[6];
                for (int i = 0; i < 6; i++) {
                    net.minecraftforge.common.util.ForgeDirection dir = net.minecraftforge.common.util.ForgeDirection.getOrientation(i);
                    com.sc.conduit.ConduitMode mode = b.mode(kind, dir);
                    boolean connector = b.connectorAt(kind, dir);
                    modes[i] = mode == com.sc.conduit.ConduitMode.OFF || connector || b.linksTo(kind, dir)
                            ? mode.ordinal() | (connector ? 16 : 0) : -1;
                }
                tag.setIntArray("scCm" + kind.ordinal(), modes);
            }
        }
        if (te instanceof com.sc.tileentity.TileEntityQuarrySC) {
            com.sc.tileentity.TileEntityQuarrySC q = (com.sc.tileentity.TileEntityQuarrySC) te;
            tag.setInteger("scQuarrySt", q.getStatus().ordinal());
            tag.setString("scOwner", q.getOwner() == null ? "" : q.getOwner());
            if (q.isExo()) {
                tag.setBoolean("scQuarryExo", true);
                tag.setDouble("scQuarryHauls", q.haulsPerSecond());
            } else {
                int[] a = q.area();
                if (a != null && !q.isDone() && q.getLayerY() >= a[5]) {
                    tag.setInteger("scQuarryLayer", Math.min(q.getLayerY(), a[4]));
                    tag.setInteger("scQuarryBottom", a[5]);
                }
            }
        }
        if (te instanceof com.sc.tileentity.TileEntityFieldGeneratorSC) {
            field((com.sc.tileentity.TileEntityFieldGeneratorSC) te, tag);
        }
        if (te instanceof TileEntityEnergyBase && !(te instanceof com.sc.tileentity.TileEntityFieldGeneratorSC)
                && !(te instanceof com.sc.tileentity.TileEntityShowerSC) && !(te instanceof com.sc.tileentity.TileEntityWirelessSC)
                && !(te instanceof com.sc.tileentity.TileEntityArmorStationSC) && !(te instanceof com.sc.tileentity.TileEntityQuarrySC)
                && !((TileEntityEnergyBase) te).isPowerOn()) {                // (the shower, wireless and quarry say so in their status)
            tag.setBoolean("scOff", true);
        }
        if (te instanceof com.sc.tileentity.TileEntityGeneratorSC
                && com.sc.tileentity.TileEntityGeneratorSC.radiationBase(((com.sc.tileentity.TileEntityGeneratorSC) te).getGeneratorType()) > 0) {
            com.sc.tileentity.TileEntityGeneratorSC g = (com.sc.tileentity.TileEntityGeneratorSC) te;
            tag.setFloat("scRad", com.sc.util.ConfigSC.radiation ? g.radiationLevel() * com.sc.util.ConfigSC.radiationMultiplier : 0F);
            tag.setInteger("scRadR", g.radiationRadiusNow());
            tag.setBoolean("scRadShield", g.isShielded());
        }
        if (te instanceof com.sc.tileentity.TileEntityGeneratorSC
                && ((com.sc.tileentity.TileEntityGeneratorSC) te).getGeneratorType() == com.sc.energy.GeneratorType.TOKAMAK_XV) {
            com.sc.tileentity.TileEntityGeneratorSC g = (com.sc.tileentity.TileEntityGeneratorSC) te;
            tag.setBoolean("scTokSv", g.isSvOutput());                 // its output tier is outputTier() above: SV or XV
            if (g.isBigRunning()) {
                tag.setInteger("scBig", 2);
                tag.setInteger("scStab", Math.round(g.getStability()));
            } else if (g.isBigReady()) {
                tag.setInteger("scBig", 1);
            }
        }
        if (te instanceof com.sc.tileentity.TileEntityGeneratorSC && ((com.sc.tileentity.TileEntityGeneratorSC) te).singular()) {
            com.sc.tileentity.SingularReactorSC s = ((com.sc.tileentity.TileEntityGeneratorSC) te).getSingular();
            tag.setInteger("scSingPhase", s.getPhase());
            tag.setInteger("scSingMass", (int) Math.round(s.getMass() * 1000));
            tag.setInteger("scSingCont", Math.round(s.getContainment()));
            tag.setInteger("scSingOut", s.outputNow());
            tag.setInteger("scSingEvent", s.getEvent());
            tag.setBoolean("scSingReady", s.isReady());
            tag.setInteger("scSingSm", s.getSmStored());
            tag.setInteger("scSingSmPorts", s.smPortCount());          // МК-5: no port with singular matter yet - say how to make one
        }
        if (te instanceof com.sc.tileentity.TileEntityArmorStationSC) {
            com.sc.tileentity.TileEntityArmorStationSC st = (com.sc.tileentity.TileEntityArmorStationSC) te;
            long gas = 0, cap = 0;
            for (com.sc.util.ArmorGasSC.Gas g : com.sc.util.ArmorGasSC.Gas.values()) {
                gas += st.shownAmount(g);
                cap += st.shownCapacity(g);
            }
            int pieces = 0;
            for (int i = 0; i < com.sc.tileentity.TileEntityArmorStationSC.SLOTS; i++) {     // the armour slots, not the modules
                pieces += st.getStackInSlot(i) != null ? 1 : 0;
            }
            int modules = 0;
            for (int i = com.sc.tileentity.TileEntityArmorStationSC.FIRST_UPGRADE_SLOT; i < com.sc.tileentity.TileEntityArmorStationSC.ALL_SLOTS; i++) {
                ItemStack s = st.getStackInSlot(i);
                modules += s == null ? 0 : s.stackSize;
            }
            tag.setInteger("scStationModules", modules);
            tag.setInteger("scStationSt", st.getStatus());
            tag.setInteger("scStationGas", (int) Math.min(Integer.MAX_VALUE, gas));
            tag.setInteger("scStationCap", (int) Math.min(Integer.MAX_VALUE, cap));
            tag.setInteger("scStationPieces", pieces);
            NBTTagCompound tanks = new NBTTagCompound();
            for (com.sc.util.ArmorGasSC.Gas g : com.sc.util.ArmorGasSC.Gas.values()) {
                if (st.tankAmount(g) > 0) {
                    tanks.setInteger(g.key(), st.tankAmount(g));
                }
            }
            tag.setTag("scStationTanks", tanks);
            tag.setInteger("scStationTankCap", st.tankCapacity());
            NBTTagCompound caps = new NBTTagCompound();
            for (com.sc.util.ArmorGasSC.Gas g : com.sc.util.ArmorGasSC.Gas.values()) {
                caps.setInteger(g.key(), st.tankCapacity(g));
            }
            tag.setTag("scStationTankCaps", caps);
            if (te instanceof com.sc.tileentity.TileEntitySingularStationSC) {
                com.sc.tileentity.TileEntitySingularStationSC ss = (com.sc.tileentity.TileEntitySingularStationSC) te;
                com.sc.tileentity.SingularProcessSC p = ss.getProcess();
                tag.setInteger("scSingProc", p == null ? 0 : p.kind + 1);
                if (p != null) {
                    tag.setInteger("scSingPct", (int) Math.round(p.progress * 100));
                    tag.setInteger("scSingLeft", ss.ticksLeft());
                    tag.setBoolean("scSingPaused", ss.isPausedOff() || ss.getShortMask() != 0);
                }
                tag.setInteger("scSingStab", ss.getStabilisers());
                tag.setBoolean("scSingRes", ss.hasResonance());
            }
        }
        if (te instanceof com.sc.tileentity.TileEntityGravStabiliserSC) {
            com.sc.tileentity.TileEntitySingularStationSC ss = ((com.sc.tileentity.TileEntityGravStabiliserSC) te).station();
            tag.setBoolean("scStabLinked", ss != null);
            tag.setBoolean("scStabWork", ss != null && ss.isWorking());
        }
        if (te instanceof com.sc.tileentity.TileEntityShowerSC) {
            com.sc.tileentity.TileEntityShowerSC sh = (com.sc.tileentity.TileEntityShowerSC) te;
            tag.setInteger("scShowerSt", sh.getStatus());
            tag.setInteger("scShowerWater", sh.getTank().getFluidAmount());
            tag.setInteger("scShowerPlayers", sh.getPlayers());
        }
        if (te instanceof com.sc.tileentity.TileEntityWirelessSC) {
            com.sc.tileentity.TileEntityWirelessSC w = (com.sc.tileentity.TileEntityWirelessSC) te;
            int[] p = w.partnerPos();
            tag.setInteger("scWlKind", w.getKind());
            tag.setInteger("scWlSt", w.getStatus());
            tag.setBoolean("scWlLinked", w.hasLink());
            if (player != null && w.allowed(player)) {              // where the other end is: only for those with access
                tag.setBoolean("scWlCoords", true);
                tag.setInteger("scWlX", p[0]);
                tag.setInteger("scWlY", p[1]);
                tag.setInteger("scWlZ", p[2]);
                tag.setInteger("scWlDim", p[3]);
            }
            tag.setInteger("scWlDist", w.getDistance());
            tag.setInteger("scWlLoss", w.getLossPct());
            tag.setInteger("scWlFlow", w.getFlow());
            tag.setBoolean("scWlGiving", w.isGiving());
            ItemStack crystal = w.getStackInSlot(com.sc.tileentity.TileEntityWirelessSC.SLOT_CRYSTAL);
            long pair = com.sc.item.ItemEntangledCrystalSC.pairOf(crystal);
            if (pair != 0) {
                tag.setString("scWlPair", com.sc.item.ItemEntangledCrystalSC.pairName(pair));
                tag.setInteger("scWlLife", (int) Math.ceil(com.sc.item.ItemEntangledCrystalSC.lifeOf(crystal) * 100.0
                        / com.sc.item.ItemEntangledCrystalSC.LIFE_MAX));
            }
        }
        if (te instanceof com.sc.tileentity.TileEntityTankSC) {
            com.sc.tileentity.TileEntityTankSC tank = (com.sc.tileentity.TileEntityTankSC) te;
            tag.setInteger("scTankCap", tank.getTank().getCapacity());
            tag.setBoolean("scTankOut", tank.isAutoOutput());
            FluidStack f = tank.getTank().getFluid();
            if (f != null && f.amount > 0) {
                tag.setString("scTankFluid", f.getFluid().getName());
                tag.setInteger("scTankAmount", f.amount);
            }
        }
        if (te instanceof com.sc.tileentity.TileEntitySettlementCoreSC) {
            settlementCore((com.sc.tileentity.TileEntitySettlementCoreSC) te, tag);
        }
        if (te instanceof com.sc.tileentity.TileEntityEnergyBankSC) {   // СТ-3
            com.sc.tileentity.TileEntityEnergyBankSC b = (com.sc.tileentity.TileEntityEnergyBankSC) te;
            tag.setLong("scBankEu", b.energy());
            tag.setLong("scBankCap", b.capacity());
            tag.setInteger("scBankSize", b.formed() ? b.size() : 0);
            if (!b.formed()) {
                tag.setInteger("scBankBad", b.badReason());
                int[] at = b.badAt();
                if (at != null && at.length == 3) {
                    tag.setIntArray("scBankBadAt", at);
                }
            }
        }
        if (te instanceof com.sc.tileentity.TileEntityEnergyBankPortSC) {   // СТ-3
            tag.setBoolean("scBankOut", ((com.sc.tileentity.TileEntityEnergyBankPortSC) te).isOut());
        }
        if (te instanceof com.sc.tileentity.TileEntityDataPortSC) {       // ГН-2
            com.sc.tileentity.TileEntityDataPortSC dp = (com.sc.tileentity.TileEntityDataPortSC) te;
            tag.setInteger("scDpMode", dp.mode());
            int[] at = dp.boundAt();
            if (at != null) {
                tag.setIntArray("scDpAt", at);
            }
            tag.setBoolean("scDpPower", dp.powered());
        }
        return tag;
    }

    /** СТ-3: "4 000 000 000" in Russian, "4,000,000,000" in English (as the bank's screen). */
    private static String num(long v) {
        String s = com.sc.bridge.BridgeMathSC.group(v);
        return "ru".equals(Lang.trOr("sc.book.lang", "en")) ? s : s.replace(' ', ',');
    }

    /**
     * ПП-6: a settlement core is a field that takes no energy and whose settings nobody changes - none of the field's
     * lines (buffer, tier, state, shape, owner), only its dome: the name and the size (the core's right-click line
     * without the reader's Trust), or «no settlement» (a core put by a command; a record of its id standing elsewhere).
     */
    private static void settlementCore(com.sc.tileentity.TileEntitySettlementCoreSC c, NBTTagCompound tag) {
        for (String k : new String[]{"scEnergy", "scMax", "scIn", "scOut", "scSource", "scSink", "scOff", "scFieldRole", "scFieldMaster",
                "scFieldMasterE", "scFieldMX", "scFieldMY", "scFieldMZ", "scFieldSt", "scFieldMode", "scFieldNodes", "scOwner"}) {
            tag.removeTag(k);
        }
        com.sc.settle.SettlementRegistrySC r = com.sc.settle.SettlementSC.registry(c.getWorldObj());
        com.sc.settle.SettlementRegistrySC.Settlement s = r == null || c.settlementId() < 0 ? null : r.byId(c.settlementId());
        boolean ours = s != null && s.x == c.xCoord && s.z == c.zCoord;
        tag.setInteger("scSettleSize", ours ? s.size : -1);
        tag.setInteger("scSettleName", ours ? com.sc.settle.npc.NpcNamesSC.code(s.nameElement, s.nameNumber) : 0);
    }

    /** A transmitter / receiver: status, the other end, distance and loss; a translator: pair, role, the other end, crystal. */
    private static void wireless(NBTTagCompound t, List<String> tip) {
        int kind = t.getInteger("scWlKind"), st = t.getInteger("scWlSt");
        // a receiving end that works says "Receiving", not "Sending"
        boolean rx = kind == com.sc.tileentity.TileEntityWirelessSC.RECEIVER
                || kind == com.sc.tileentity.TileEntityWirelessSC.QUANTUM && !t.getBoolean("scWlGiving");
        tip.add(Lang.tr("sc.wl.status." + st + (st == com.sc.tileentity.TileEntityWirelessSC.ST_OK && rx ? ".rx" : "")));
        if (kind == com.sc.tileentity.TileEntityWirelessSC.QUANTUM) {
            if (t.hasKey("scWlPair")) {
                tip.add(Lang.tr("sc.waila.wl.pair", t.getString("scWlPair"), Lang.tr(t.getBoolean("scWlGiving") ? "sc.wl.btn.give" : "sc.wl.btn.take"),
                        t.getInteger("scWlLife")));
            }
            if (t.getBoolean("scWlCoords") && (st == com.sc.tileentity.TileEntityWirelessSC.ST_OK
                    || st == com.sc.tileentity.TileEntityWirelessSC.ST_FULL || st == com.sc.tileentity.TileEntityWirelessSC.ST_IDLE)) {
                tip.add(Lang.tr("sc.waila.wl.other", Lang.trOr("sc.wl.dim." + t.getInteger("scWlDim"), Lang.tr("sc.wl.dim.other", t.getInteger("scWlDim"))),
                        t.getInteger("scWlX"), t.getInteger("scWlY"), t.getInteger("scWlZ")));
            }
        } else if (t.getBoolean("scWlLinked")) {
            boolean tx = kind == com.sc.tileentity.TileEntityWirelessSC.TRANSMITTER;
            if (t.getBoolean("scWlCoords")) {
                tip.add(Lang.tr(tx ? "sc.waila.wl.to" : "sc.waila.wl.from", t.getInteger("scWlX"), t.getInteger("scWlY"), t.getInteger("scWlZ")));
            } else {
                tip.add(Lang.tr(tx ? "sc.waila.wl.to.hidden" : "sc.waila.wl.from.hidden"));
            }
            if (t.getInteger("scWlDist") > 0) {
                tip.add(Lang.tr("sc.waila.wl.dist", t.getInteger("scWlDist"), t.getInteger("scWlLoss")));
            }
        }
        if (t.getInteger("scWlFlow") > 0) {
            tip.add(Lang.tr("sc.waila.wl.flow", t.getInteger("scWlFlow")));
        }
    }

    /**
     * A field generator: master or node (and where its master is), the field's state, shape, nodes and
     * owner. A node hands all its energy on, so it shows its master's buffer - or none if that isn't loaded.
     */
    private static void field(com.sc.tileentity.TileEntityFieldGeneratorSC f, NBTTagCompound tag) {
        tag.setBoolean("scFieldRole", true);
        tag.setBoolean("scFieldMaster", f.isMaster());
        com.sc.tileentity.TileEntityFieldGeneratorSC m = f.isMaster() ? f : null;
        if (!f.isMaster()) {
            NBTTagCompound saved = new NBTTagCompound();               // the master's position isn't exposed: read it from the save
            f.writeToNBT(saved);
            if (saved.hasKey("MasterX")) {
                int mx = saved.getInteger("MasterX"), my = saved.getInteger("MasterY"), mz = saved.getInteger("MasterZ");
                tag.setInteger("scFieldMX", mx);
                tag.setInteger("scFieldMY", my);
                tag.setInteger("scFieldMZ", mz);
                World w = f.getWorldObj();
                TileEntity at = w != null && w.blockExists(mx, my, mz) ? w.getTileEntity(mx, my, mz) : null;
                if (at instanceof com.sc.tileentity.TileEntityFieldGeneratorSC && ((com.sc.tileentity.TileEntityFieldGeneratorSC) at).isMaster()) {
                    m = (com.sc.tileentity.TileEntityFieldGeneratorSC) at;
                }
            }
            if (m != null) {
                tag.setInteger("scEnergy", m.getEnergyStored());
                tag.setInteger("scMax", m.getMaxEnergyStored());
                tag.setBoolean("scFieldMasterE", true);
            } else {
                for (String k : new String[]{"scEnergy", "scMax", "scIn", "scOut", "scSource", "scSink"}) {
                    tag.removeTag(k);
                }
            }
        }
        if (m != null) {
            tag.setInteger("scFieldSt", m.isActive() ? 0 : m.isForeignNear() ? 4 : !m.isPowerOn() ? 3 : m.isRedstoneOff() ? 2 : 1);
            tag.setInteger("scFieldMode", m.getMode().ordinal());
            tag.setInteger("scFieldNodes", m.getNodeCount());
        }
        String owner = m != null ? m.getOwner() : f.getOwner();
        tag.setString("scOwner", owner == null ? "" : owner);
    }

    private static Tier tier(int ordinal) {
        Tier[] v = Tier.values();
        return v[ordinal >= 0 && ordinal < v.length ? ordinal : 0];
    }
}
