package com.gregtechceu.gtceu;

import com.gregtechceu.gtceu.common.CommonProxy;
import com.gregtechceu.gtceu.config.ConfigHolder;
import com.mojang.serialization.Codec;
import net.minecraft.resources.Identifier;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

@Mod(GTCEu.MOD_ID)
public class GTCEu {

    public static final String MOD_ID = "gtceu";
    public static final String NAME = "GTCEu";
    public static final Logger LOGGER = LogManager.getLogger(NAME);
    private static final Identifier TEMPLATE_LOCATION = Identifier.fromNamespaceAndPath(MOD_ID, "");
    public static final Codec<Identifier> GTCEU_ID = Codec.STRING.comapFlatMap(
            str -> Identifier.read(appendIdString(str)),
            id -> id.getNamespace().equals(MOD_ID) ? id.getPath() : id.toString());

    public GTCEu(IEventBus modBus) {
        ConfigHolder.init();
        CommonProxy.init(modBus);
    }

    public static Identifier id(String path) {
        if (path.isBlank()) return TEMPLATE_LOCATION;
        int separator = path.indexOf(':');
        if (separator > 0) return Identifier.tryParse(path);
        if (separator == 0) path = path.substring(1);
        if (path.chars().anyMatch(Character::isUpperCase)) {
            String normalized = normalizePath(path);
            LOGGER.warn("Resource location {} has uppercase characters, which are not allowed. Renaming resource location to {}",
                    path, normalized);
            path = normalized;
        }
        return TEMPLATE_LOCATION.withPath(path);
    }

    // Same word/number boundary rules as 1.21.1's FormattingUtil.
    private static String normalizePath(String path) {
        StringBuilder result = new StringBuilder();
        for (int i = 0; i < path.length(); i++) {
            char current = path.charAt(i);
            result.append(Character.toLowerCase(current));
            if (i + 1 == path.length()) break;
            char next = path.charAt(i + 1);
            if (current == '_' || next == '_') continue;
            boolean nextIsUpper = Character.isUpperCase(next);
            if (Character.isUpperCase(current) && nextIsUpper) continue;
            if (nextIsUpper || Character.isDigit(current) ^ Character.isDigit(next)) result.append('_');
        }
        return result.toString();
    }

    public static String appendIdString(String id) {
        int separator = id.indexOf(':');
        return separator > 0 ? id : separator == 0 ? MOD_ID + id : MOD_ID + ':' + id;
    }
}
