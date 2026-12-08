#!/usr/bin/env python3
"""Project the F01 fluid UI boundary onto remapped generated ModularUI Java sources."""

import argparse
from pathlib import Path


def replace_once(text, old, new):
    if text.count(old) != 1:
        raise ValueError(f"Expected exactly one F01 snapshot fragment: {old[:120]!r}")
    return text.replace(old, new, 1)


def remove_imports(text, *imports):
    for name in imports:
        text = replace_once(text, f"import {name};\n", "")
    return text


def replace_region(text, start, end, new):
    if text.count(start) != 1 or text.count(end) != 1:
        raise ValueError(f"Cannot locate F01 snapshot region between {start!r} and {end!r}")
    return text[:text.index(start)] + new + text[text.index(end, text.index(start)):]


def port_display(text):
    text = replace_once(text, "            if (!this.flipLighterThanAir || !fluid.getFluid().getFluidType().isLighterThanAir()) y += h - newH;",
                        "            // No lighter-than-air fluid metadata in the F01 model.\n            y += h - newH;")
    return replace_region(text, "    /**\n     * Determines if a partially filled fluid", "    public W flipLighterThanAir(",
                          "    /** Retains the setting for callers; F01 always draws partial fills bottom-up. */\n")


def port_slot(text):
    text = remove_imports(text,
                          "net.neoforged.neoforge.capabilities.Capabilities",
                          "net.neoforged.neoforge.common.SoundActions",
                          "net.minecraft.world.item.ItemStack",
                          "net.minecraft.world.level.material.Fluids",
                          "brachy.modularui.fabric.storage.FluidTank")
    # Snapshot hints advertise container interactions, including on phantom slots.
    # Retain only the hint that describes the supported empty-cursor control.
    text = replace_region(text, "        boolean fills = this.syncHandler.canFillSlot(),", "        if (fluid != null && !fluid.isEmpty()) {\n            tooltip.add(LangUtil",
                          '''        if (phantom && (this.syncHandler.canFillSlot() || this.syncHandler.canDrainSlot())) {
            if (Interactable.hasShiftDown()) {
                if (this.syncHandler.controlsAmount() || this.syncHandler.canDrainSlot()) {
                    tooltip.addLine(Text.EMPTY);
                    tooltip.addLine(Text.lang("modularui.fluid.scroll"));
                }
            } else {
                tooltip.addLine(Text.EMPTY);
                tooltip.addLine(Text.lang("modularui.fluid.controls_info"));
            }
        }
''')
    text = replace_region(text, "        if (!this.syncHandler.canFillSlot() && !this.syncHandler.canDrainSlot()) {",
                          "    @Override\n    public @NotNull Result onKeyPressed(",
                          '''        // F01 does not transfer fluid to or from carried items.
        if (!this.syncHandler.phantom() || !MCHelper.getPlayer().containerMenu.getCarried().isEmpty()) {
            return Result.IGNORE;
        }
        if (!this.syncHandler.canFillSlot() && !this.syncHandler.canDrainSlot()) {
            return Result.ACCEPT;
        }
        MouseData mouseData = MouseData.create(button);
        this.syncHandler.syncToServer(FluidSlotSyncHandler.SYNC_CLICK, mouseData::writeToPacket);
        return Result.SUCCESS;
    }

    @Override
    public boolean onMouseScrolled(double scrollX, double scrollY) {
        if (!this.syncHandler.phantom() || !MCHelper.getPlayer().containerMenu.getCarried().isEmpty() || scrollY == 0) {
            return false;
        }
        if ((scrollY > 0 && !this.syncHandler.canFillSlot()) || (scrollY < 0 && !this.syncHandler.canDrainSlot())) {
            return false;
        }
        MouseData mouseData = MouseData.create(scrollY > 0 ? 1 : -1);
        this.syncHandler.syncToServer(FluidSlotSyncHandler.SYNC_SCROLL, mouseData::writeToPacket);
        return true;
    }

''')
    return replace_region(text, "            if (ingredient.getFluid() != Fluids.EMPTY) {",
                          "            this.syncHandler.setValue(ingredient);",
                          '''            ingredient = ingredient.copyWithAmount(this.syncHandler.controlsAmount() ? 1000 : 1);
''')


def port_sync(text):
    text = remove_imports(text,
                          "brachy.modularui.utils.handlers.fluid.FluidTankHandler",
                          "net.minecraft.sounds.SoundEvent",
                          "net.minecraft.sounds.SoundSource",
                          "net.minecraft.world.entity.player.Player",
                          "net.minecraft.world.item.ItemStack",
                          "net.neoforged.neoforge.capabilities.Capabilities",
                          "net.neoforged.neoforge.common.SoundAction",
                          "net.neoforged.neoforge.common.SoundActions",
                          "net.neoforged.neoforge.fluids.FluidActionResult",
                          "net.neoforged.neoforge.fluids.FluidType",
                          "net.neoforged.neoforge.fluids.FluidUtil",
                          "net.neoforged.neoforge.fluids.capability.IFluidHandlerItem")
    text = replace_once(text, "    private final IFluidHandler fluidHandler;\n", "")
    text = replace_region(text, "    /**\n     * The index of this slot's contents", "    @Accessors(fluent = false)",
                          "    /** Index in the enclosing multi-tank handler, or UNKNOWN_TANK_INDEX. */\n")
    text = replace_once(text, "        this.fluidHandler = FluidTankHandler.getTankFluidHandler(fluidTank);\n", "")
    text = replace_once(text, "        // use getTankFluidHandler here too so it'll always insert/extract from/to the correct slot\n"
                        "        this.fluidHandler = FluidTankHandler.getTankFluidHandler(this.fluidTank);\n", "")
    text = replace_once(text, "        if (current.isEmpty() && this.cache.isEmpty()) return true;\n", "")
    text = replace_once(text, "        this.cache = value.copy();",
                        "        this.cache = value.copy();\n"
                        "        if (this.phantom && !this.cache.isEmpty()) this.lastStoredPhantomFluid = this.cache.copy();")
    text = replace_once(text, "    public static final int UNKNOWN_TANK_INDEX = -1;",
                        "    private static final int BUCKET_VOLUME = 1000;\n    public static final int UNKNOWN_TANK_INDEX = -1;")
    return replace_region(text, "        } else if (id == SYNC_CLICK) {", "    public FluidSlotSyncHandler controlsAmount(",
                          '''        } else if (id == SYNC_CLICK || id == SYNC_SCROLL) {
            // Non-phantom fluid-container transfers and carried-item sampling are deferred in F01.
            if (this.phantom && getSyncManager().getPlayer().containerMenu.getCarried().isEmpty()) {
                MouseData mouse = MouseData.readPacket(buf);
                if (id == SYNC_CLICK) tryClickPhantom(mouse);
                else if (mouse.mouseButton() == 1 || mouse.mouseButton() == -1) tryScrollPhantom(mouse);
            }
        } else if (id == SYNC_CONTROLS_AMOUNT) {
            this.controlsAmount = buf.readBoolean();
        }
    }

    public void tryClickPhantom(MouseData mouseData) {
        FluidStack current = this.fluidTank.getFluid();
        if (mouseData.isLeftMouseButton() && this.canFillSlot) {
            if (!current.isEmpty() && this.controlsAmount) {
                this.fluidTank.fill(current.copyWithAmount(BUCKET_VOLUME), IFluidHandler.FluidAction.EXECUTE);
            } else if (current.isEmpty() && this.lastStoredPhantomFluid != null) {
                this.fluidTank.fill(this.lastStoredPhantomFluid.copyWithAmount(this.controlsAmount ? BUCKET_VOLUME : 1),
                        IFluidHandler.FluidAction.EXECUTE);
            }
        } else if (this.canDrainSlot && (mouseData.isLeftMouseButton() || mouseData.isRightMouseButton())) {
            int amount = this.controlsAmount && !mouseData.shift() ? BUCKET_VOLUME : Integer.MAX_VALUE;
            this.fluidTank.drain(amount, IFluidHandler.FluidAction.EXECUTE);
        }
    }

    public void tryScrollPhantom(MouseData mouseData) {
        int amount = mouseData.mouseButton();
        if (mouseData.shift()) amount *= 10;
        if (mouseData.ctrl()) amount *= 100;
        if (mouseData.alt()) amount *= 1000;
        if (amount > 0 && this.canFillSlot) {
            FluidStack current = this.fluidTank.getFluid();
            if (current.isEmpty() && this.lastStoredPhantomFluid != null) {
                this.fluidTank.fill(this.lastStoredPhantomFluid.copyWithAmount(this.controlsAmount ? amount : 1),
                        IFluidHandler.FluidAction.EXECUTE);
            } else if (!current.isEmpty() && this.controlsAmount) {
                this.fluidTank.fill(current.copyWithAmount(amount), IFluidHandler.FluidAction.EXECUTE);
            }
        } else if (amount < 0 && this.canDrainSlot) {
            this.fluidTank.drain(-amount, IFluidHandler.FluidAction.EXECUTE);
        }
    }

''')


def apply(root):
    if (root / "brachy/modularui").is_dir():
        root = root / "brachy/modularui"
    edits = {}
    for name, port in (
        ("widgets/slot/FluidSlot.java", port_slot),
        ("widgets/AbstractFluidDisplayWidget.java", port_display),
        ("value/sync/FluidSlotSyncHandler.java", port_sync),
    ):
        path = root / name
        try:
            source = path.read_text(encoding="utf-8")
            if "import brachy.modularui.fabric.storage.FluidStack;" not in source:
                raise ValueError("global fluid type remap must run before port_fluids")
            edits[path] = port(source)
        except ValueError as exc:
            raise ValueError(f"{path}: {exc}") from exc
    for path, source in edits.items():
        path.write_text(source, encoding="utf-8")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("java_root", type=Path, help="generated Java source or brachy/modularui package root")
    apply(parser.parse_args().java_root)


if __name__ == "__main__":
    main()
