# Fabric 1.21.1 network contract

Keel & Crucible is required on clients joining a Fabric K&C server. Fabric wire version `2` is independent of the NeoForge protocol and requires the F15 menu contract. This is not a mixed-loader protocol.

| ID | Phase and direction | Message / consumer |
| --- | --- | --- |
| `gtceu:hello` | Configuration, server to client | Two 32-bit integers: server version and per-connection challenge. Sent only after Fabric sees the client's receive capability. |
| `gtceu:hello_reply` | Configuration, client to server | Client version and echoed challenge. The server thread completes the configuration task only for a valid reply. No capability, wrong version or challenge, and a missing reply all stop the join. The challenge correlates the exchange; it does not replace vanilla authentication. |
| `gtceu:send_world_id` | Play, server to client | Bounded UTF-8 string, up to 256 UTF-16 code units, no blank IDs, control characters or trailing bytes. This is an immutable snapshot on the client thread, scoped to the current play listener. |

The world ID is read from overworld SavedData `gtceu_world_id.dat` under `data.id`, as on NeoForge. The first join creates it if absent; valid existing IDs are not regenerated at reload or reconnect. The ID by itself is not a path, credential or authorization token. No game mutation is performed on a decode or configuration network thread.

Use `GTFabricNetwork.isReady` on the server thread, in addition to any feature's own channel and authorization checks. A player name, UUID from a DTO, or receipt of an arbitrary packet is not proof that a connection owns a gameplay object. Client integrations can read `GTClientNetwork.worldId()` on their main thread.

F14 does not register no-op receivers for native gameplay whose producers and consumers are not yet ported. Monitor-group edits, key actions, image requests/responses, terminal settings, cape changes, hazard updates, prospection and autobuild highlighting need their gameplay bindings. ModularUI has its own projected protocol; F15 owns its menu lifecycle and authoritative routing.

`./gradlew build verifyGameTests` exercises protocol registration in all four Fabric configuration/play registries, bounded round trips and decoder rejection, and the native world save key. Codec checks run against in-memory buffers and do not inject malformed input into a server.
