#!/usr/bin/env python3
"""Project Forge-specific item slot code onto the F01 vanilla handler adapters."""

import argparse
from pathlib import Path
import re


def replace(text, old, new):
    if text.count(old) != 1:
        raise ValueError(f"snapshot mismatch: expected one occurrence of {old!r}")
    return text.replace(old, new, 1)


def replace_regex(text, pattern, new):
    result, count = re.subn(pattern, new, text, flags=re.S)
    if count != 1:
        raise ValueError(f"snapshot mismatch: expected one match for {pattern!r}, found {count}")
    return result


def modular_slot(text):
    for name in (
        "brachy.modularui.core.mixins.common.SlotAccessor",
        "brachy.modularui.core.mixins.common.CombinedInvWrapperAccessor",
        "brachy.modularui.fabric.storage.IItemHandlerModifiable",
    ):
        text = replace(text, f"import {name};\n", "")
    text = replace(text, "    public void setChanged() {", "    protected void onSlotMutation() {")
    for requirement in ("must use", "must NOT use"):
        text = replace(text, f"{requirement} forge player inventory wrapper", f"{requirement} a player inventory wrapper")
    text = replace(
        text,
        "        ((SlotAccessor) this).setContainer(player.getInventory());",
        "        if (this.container != player.getInventory()) {\n"
        "            throw new IllegalArgumentException(\"The wrapper must belong to the supplied player's inventory.\");\n"
        "        }",
    )
    text = replace(
        text,
        "return other instanceof SlotItemHandler slotItemHandler && slotItemHandler.getItemHandler() == this.getItemHandler();",
        "return super.isSameInventory(other);",
    )
    text = replace_regex(
        text,
        r"(public static boolean isPlayerSlot\(SlotItemHandler slot\) \{\n).*?\n    }",
        r"\g<1>        return isPlayerSlot((Slot) slot);\n    }",
    )
    return replace_regex(
        text,
        r"(public static Player getPlayerFromInventorySlot\(SlotItemHandler slot\) \{\n).*?\n    }",
        r"\g<1>        return getPlayerFromInventorySlot((Slot) slot);\n    }",
    )


def player_slot_type(text):
    # Handler slots backed by Inventory now expose the same absolute slot index as vanilla.
    text = replace_regex(text, r"import brachy\.modularui\.fabric\.storage\.SlotItemHandler;\n"
                        r"(?:import brachy\.modularui\.fabric\.storage\.\w*InvWrapper;\n)+", "")
    return replace_regex(
        text,
        r"        int index = slot\.getSlotIndex\(\);.*?(?=        if \(index < 9\) return HOTBAR;)",
        "        if (!(slot.container instanceof Inventory)) return null;\n"
        "        int index = slot.getContainerSlot();\n"
        "        if (index < 0 || index >= slot.container.getContainerSize()) return null;\n",
    )


def modular_sync_manager(text):
    text = replace(text, "import net.minecraft.world.entity.player.Inventory;\n", "")
    for name in ("IItemHandler", "SlotItemHandler", "PlayerInvWrapper", "PlayerMainInvWrapper"):
        text = replace(text, f"import brachy.modularui.fabric.storage.{name};\n", "")
    text = replace(
        text, "import brachy.modularui.widgets.slot.PlayerSlotGroup;\n",
        "import brachy.modularui.widgets.slot.PlayerSlotGroup;\nimport brachy.modularui.widgets.slot.PlayerSlotType;\n",
    )
    return replace_regex(
        text,
        r"(private static boolean isPlayerSlot\(Slot slot\) \{\n).*?\n    }",
        r"\g<1>        if (slot == null) return false;\n"
        r"        PlayerSlotType type = PlayerSlotType.getPlayerSlotType(slot);\n"
        r"        return type == PlayerSlotType.HOTBAR || type == PlayerSlotType.MAIN_INVENTORY;\n    }",
    )


def crafting_slot(text):
    for name in ("common.CommonHooks", "event.EventHooks"):
        text = replace(text, f"import net.neoforged.neoforge.{name};\n", "")
    text = replace(text, "            EventHooks.firePlayerCraftingEvent(getPlayer(), stack, this.getCraftSlots());\n", "")
    for statement in ("CommonHooks.setCraftingPlayer(player);", "CommonHooks.setCraftingPlayer(null);"):
        text = replace(text, f"        {statement}\n", "")
    return text


def crafting_container(text):
    text = replace(text, "        this.setSlot(slot + this.startIndex, stack, true);", "        this.setSlot(slot, stack, true);")
    text = replace(
        text, "        if (startIndex + this.size > delegate.getSlots()) {",
        "        if (startIndex < 0 || startIndex > delegate.getSlots() - this.size) {",
    )
    return replace(
        text, "    public void setSlot(int slot, @NotNull ItemStack stack, boolean notify) {\n",
        "    public void setSlot(int slot, @NotNull ItemStack stack, boolean notify) {\n"
        "        if (slot < 0 || slot >= this.size) return;\n",
    )


def main(java_root):
    base = java_root / "brachy/modularui"
    for name, transform in {
        "widgets/slot/ModularSlot.java": modular_slot,
        "widgets/slot/PlayerSlotType.java": player_slot_type,
        "widgets/slot/ModularCraftingSlot.java": crafting_slot,
        "widgets/slot/CraftingContainerWrapper.java": crafting_container,
        "value/sync/ModularSyncManager.java": modular_sync_manager,
    }.items():
        path = base / name
        try:
            path.write_text(transform(path.read_text()))
        except ValueError as exc:
            raise ValueError(f"{name}: {exc}") from exc


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("java_root", type=Path, help="generated Java root after storage import remapping")
    main(parser.parse_args().java_root)
