# Fabric 1.21.1 UI parity: F21/F22 follow-up

**Known difference (F16):** On the Bronze Steam Compressor at GUI scale 2, a physical held left drag of 12 cobblestone across three eligible player inventory slots distributed the items **4/4/4** on Fabric. The matching NeoForge run put **all 12 in the last slot**. Both runs used a real client, a dedicated server and the same-size viewport. This is an observed gesture difference, not a general claim about either loader's drag rules.

F16 keeps vanilla Fabric distribution and the server-owned menu's slot rules. Do not count this gesture as matched in F21/F22. Recheck the same drag on both loaders with the same key/button timing and server-side slot observations before signing off or changing behavior.
