package com.gregtechceu.gtceu.api.capability.recipe;

public enum IO {

    IN("import"),
    OUT("export"),
    BOTH("both"),
    NONE("none");

    public final String localeName;

    IO(String localeName) {
        this.localeName = localeName;
    }

    public static String getTitle() {
        return "gtceu.io.title";
    }

    public String getTooltip() {
        return "gtceu.io." + localeName;
    }

    public boolean support(IO io) {
        return this == io || (this == BOTH && io != NONE);
    }
}
