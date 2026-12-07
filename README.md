<p align="center">
  <a href="https://anchorlight.dev/products/stonelib">
    <img src=".github/assets/stonelib-logo.png" alt="StoneLib" width="480">
  </a>
</p>

<p align="center">
  The shared foundation for Anchorlight's Paper plugins: commands, messages, config, storage,
  scheduling, menus, dialogs, holograms and cross-server messaging, without the boilerplate.
</p>

<p align="center">
  <a href="https://jitpack.io/#AnchorlightDev/StoneLib"><img src="https://jitpack.io/v/AnchorlightDev/StoneLib.svg" alt="JitPack"></a>
  <img src="https://img.shields.io/badge/Paper-26.2-blue" alt="Paper 26.2">
  <img src="https://img.shields.io/badge/Java-21-orange" alt="Java 21">
</p>

---

## Contents

- [Requirements](#requirements)
- [Installation](#installation)
- [Modules](#modules)
- [Quick start](#quick-start)
- [Guides](#guides)
  - [Messages and placeholders](#messages-and-placeholders)
  - [Item sprites in messages](#item-sprites-in-messages)
  - [Displaying untrusted text safely](#displaying-untrusted-text-safely)
  - [Versioned config migration](#versioned-config-migration)
  - [MySQL storage](#mysql-storage)
  - [Cross-server messaging](#cross-server-messaging)
  - [Request/response over plugin messaging](#requestresponse-over-plugin-messaging)
  - [Regions](#regions)
  - [Pictures on maps](#pictures-on-maps)
  - [Animated displays](#animated-displays)
  - [An MCP server for AI assistants](#an-mcp-server-for-ai-assistants)
  - [Migrating from ModularEnigma Requests](#migrating-from-modularenigma-requests)
- [Migrating from 1.x](#migrating-from-1x)
- [Building from source](#building-from-source)

## Requirements

| | Version |
|---|---|
| Server | Paper `26.2` |
| Java to **run** | `21+` |
| JDK to **build** | `25` |
| LuckPerms *(optional, for `permission`)* | `5.4+` |
| Velocity *(optional, for `messaging.proxy`)* | `3.4+` |

Those two Java rows are different questions and both matter. StoneLib is compiled with
`<release>21</release>`, so the classes it emits run on a Java 21 server. Building it needs JDK 25
only because `paper-api` 26.2 is itself Java 25 and javac has to be able to *read* it.

**Do not raise the release target.** StoneLib is shaded into its consumers, and shading copies
class files verbatim rather than recompiling them - so a jar can only run on a JVM new enough for
its newest bundled class. Emitting 25 here forces every downstream plugin onto a Java 25 server
whatever they set for their own code, which shows up as an `UnsupportedClassVersionError` on first
use of any StoneLib class.

Each module is constructed directly. There is no framework, service locator or global state, so
a plugin only pays for the modules it actually uses.

## Installation

StoneLib is published through [JitPack](https://jitpack.io/#AnchorlightDev/StoneLib). Add the
repository and dependency to your `pom.xml`:

```xml
<repositories>
    <repository>
        <id>jitpack.io</id>
        <url>https://jitpack.io</url>
    </repository>
</repositories>

<dependencies>
    <dependency>
        <groupId>com.github.AnchorlightDev</groupId>
        <artifactId>StoneLib</artifactId>
        <version>v2.5.0</version>
    </dependency>
</dependencies>
```

StoneLib is a library, not a plugin, so **shade it into your jar** and relocate it along with the
libraries it brings in. Two plugins bundling different versions then cannot collide:

```xml
<plugin>
    <groupId>org.apache.maven.plugins</groupId>
    <artifactId>maven-shade-plugin</artifactId>
    <version>3.6.2</version>
    <!--
        Shade rewrites every class it packages to apply relocations, so it needs an ASM that
        understands the bytecode it reads. If YOUR plugin compiles above Java 21, the ASM bundled
        with the plugin may be too old and the build fails with
        "Unsupported class file major version". Pin a newer one here if that happens.
    -->
    <dependencies>
        <dependency>
            <groupId>org.ow2.asm</groupId>
            <artifactId>asm</artifactId>
            <version>9.9.1</version>
        </dependency>
        <dependency>
            <groupId>org.ow2.asm</groupId>
            <artifactId>asm-commons</artifactId>
            <version>9.9.1</version>
        </dependency>
    </dependencies>
    <executions>
        <execution>
            <phase>package</phase>
            <goals><goal>shade</goal></goals>
            <configuration>
                <relocations>
                    <relocation>
                        <pattern>dev.anchorlight.stonelib</pattern>
                        <shadedPattern>dev.anchorlight.yourplugin.libs.stonelib</shadedPattern>
                    </relocation>
                    <relocation>
                        <pattern>dev.dejvokep.boostedyaml</pattern>
                        <shadedPattern>dev.anchorlight.yourplugin.libs.boostedyaml</shadedPattern>
                    </relocation>
                    <relocation>
                        <pattern>com.zaxxer.hikari</pattern>
                        <shadedPattern>dev.anchorlight.yourplugin.libs.hikari</shadedPattern>
                    </relocation>
                </relocations>
            </configuration>
        </execution>
    </executions>
</plugin>
```

### What ships with StoneLib

| Dependency | Scope | Notes |
|---|---|---|
| BoostedYAML | compile | Config updating and migration |
| HikariCP | compile | MySQL connection pooling |
| sqlite-jdbc | compile | `SqliteRepository` |
| paper-api | provided | Supplied by the server; manages the Adventure version |
| mysql-connector-j | provided | Supplied by the server at runtime |
| LuckPerms API | provided | Only needed if you use `permission` |
| velocity-api | provided, optional | Only needed on a Velocity proxy |
| Floodgate API | provided, optional | Only used by `bedrock`, and only when Floodgate is installed |

## Modules

All packages live under `dev.anchorlight.stonelib`.

| Package | What it gives you |
|---|---|
| `clock` | `EventClock`, a timed event reduced to two absolute timestamps: normalised progress `p`, a session-only simulation override for testing, and `intervalScale` for stretching content pacing across runs of different lengths. `EventWindow` parses the window out of config, including the `Date` that YAML produces for an unquoted timestamp. |
| `scaling` | `Scaling` and `ScaledTarget` for community targets that scale with population, with clamps and a progress floor so a shrinking server can never invalidate work already done. `PopulationWindow` supplies the reference count as a trailing *peak*, so logging off does not shrink a shared goal. |
| `shop` | `ShopCatalog` (categories and entries from config), `ShopView` (menus, pagination, click routing) and `ShopStock` (event-wide limited stock). The action vocabulary stays in your plugin: `ShopContext` supplies the currency, the conditions and the delivery. |
| `yaml` | `DebouncedFileWriter`, state files written off the server thread, coalesced into one write per burst, atomically, with a synchronous `flush()` for `onDisable`. `YamlStore`, a flat file of plugin state with a schema-version guard and dirty tracking. Deliberately **not** `storage`: no driver behind it, so a plugin with no database can exclude `storage` from its jar and still keep its state. |
| `world` | `Terrain`, heightmap-aware placement on generated terrain - surface and floor lookups that skip leaves, a `standable` test that rejects liquid, unstable footing and low headroom, and area-uniform sampling inside the world border. |
| `sound` | `Sounds`, vanilla sound cues named from config, to a player, to everyone, at a point or within a radius. An unknown key is ignored rather than thrown. |
| `command` | `SubCommand` and `CommandRouter` for sub-command dispatch, permissions and tab completion. Replies (usage, unknown, no permission, players only) can come from config through `Feedback`, and `onNoArguments` handles the bare root command. |
| `message` | `MessageService` (MiniMessage-backed `messages.yml`, or a section of another file, with positional, named and optionally `%name%` placeholders), `Buttons` (clickable run- and suggest-command buttons), `MiniMessages`, `Sprites` (item and block icons inline in text), `LegacyColorConverter` and `UntrustedText`. |
| `config` | `VersionedConfig`, one versioned file that is **never overwritten when it fails to parse** and serves the bundled defaults until fixed, with comment-preserving writes. `ConfigManager` for a single `config.yml`, `MultiConfigManager` for several files, and `ConfigUpdater` for versioned migrations. |
| `jar` | `JarHasher`, SHA-256 and SHA-512 digests of files on disk cached by (path, size, last-modified) so a repeated scan does not rehash what has not changed. For identifying which build of a plugin is actually installed, verifying a download against a published checksum, or noticing a jar that changed without its version being bumped. Pure JDK. |
| `storage` | The `Repository` / `RecordCodec` contract with `YamlRepository`, `SqliteRepository` and `MySqlRepository` implementations, plus `LocationCodec`. |
| `storage.sql` | `DatabaseConfig`, `ConnectionPool` (HikariCP) and `SchemaMigrator` for ordered, run-once migrations. |
| `scheduler` | `PlatformScheduler`, scheduling that is correct on Paper **and Folia**: entity-bound work on the entity's scheduler (`runOn`, `entityLater`, `entityTimer`), block work on the owning region (`runAt`, `region`), server-wide work on the global scheduler and I/O on the async one. Tracks its tasks for `cancelAll()`. `SchedulerService`, a Bukkit scheduler wrapper that tracks its tasks so `cancelAll()` cleans up in `onDisable`. `supplyAsync` runs work off-thread and hands the result back on the main thread. |
| `aggregation` | `WindowedCounter`, folding high-frequency events into a rolling window per key and reporting a summary only once the window crosses a threshold you supply. Named counters plus optional per-bucket tallies, so "400 blocks broken" becomes "400 blocks broken across 30 chunks". Bounded key count, per-key report interval, idle sweep and an injectable clock. No Bukkit types, so it works on a proxy and in plain unit tests. |
| `combat` | `CombatTagService`, who is "in combat" and until when: extending re-tags, enter and leave listeners (expired vs cleared), a sweep for expiry, an injectable clock. No Bukkit types. |
| `ownership` | `BlockOwnership` (who placed a block, keyed by world plus a packed `long`, with expiry and a true nearest-owner search), `ExpiringOwners` for entity-keyed ownership, and `BlockPositions` for packing coordinates the vanilla way. |
| `invite` | `InviteRegistry`, player-to-player invitations (duels, party invites) that expire, one outgoing per sender, and a resend guard per pair so nobody can be flooded. |
| `bedrock` | `BedrockForms`, native Geyser forms (two-button modal, button list, custom form) through Floodgate when it is installed, and a no-op otherwise. Callbacks arrive on the player's own thread. |
| `update` | `UpdateChecker`, an async GitHub "latest release" check that never throws and follows repository redirects, and `Versions`, a tolerant version comparison (`v1.2` = `1.2.0`, `1.10` > `1.9`, pre-releases sort first). |
| `cooldown` | `CooldownService`, in-memory per-player cooldowns with an optional bypass permission and a check-and-apply `tryUse`. `RateLimiter` is a Bukkit-free per-key minimum interval for guarding inbound requests. |
| `menu` | `MenuHolder` and `MenuListener`, a typed `InventoryHolder` where every menu is read-only and routed to its own click handler. `SlotLayout` places entries at pinned slots and centres the rest. |
| `dialog` | `FormDialog`, a builder over Paper's Dialog API for forms (text fields, sliders, toggles, dropdowns) and button prompts (confirmations, notices, choice menus), and `FormResponse`, which clamps and defaults instead of trusting the client. **Bedrock players automatically get the equivalent Floodgate form.** |
| `hologram` | `HologramService`, holograms on native Paper `TextDisplay` entities with no plugin dependency. |
| `render` | `RenderLoop`, one async loop drawing every registered `Renderable` with distance culling, instead of a task per player. |
| `loot` | `LootTable`, weighted loot read from config (`material` / `min` / `max` / `weight` / `enchantments`) for crates, drops and rewards. |
| `permission` | `PermissionService`, LuckPerms lookups with a join-time cache and self-expiring temporary grants. |
| `messaging` | `MessageBus` and `Message`, a cross-server bus over plugin messaging. `messaging.proxy.ProxyMessageRelay` is the Velocity side. |
| `messaging.request` | `PendingRequests`, request/response correlation with timeouts for one-way transports such as plugin messages. No Bukkit types, so it works on a proxy too. |
| `region` | `Cuboid`, `RegionIndex` (chunk-bucketed position lookup), `RegionTracker` (enter/exit detection per player), `SelectionManager` and `SelectionWand` for two-corner selections. `ChunkKey` packs a chunk coordinate pair into one `long` map key and floors block coordinates into chunk coordinates - both of which are quietly wrong for negative coordinates if written by hand. |
| `block` | `SafeBlocks`, fills that only replace empty space and clears that only remove what was placed, plus `wouldOverwrite` for vetoing vanilla placements. |
| `display` | `TintPanel`, a translucent panel in any ARGB colour built from text displays, and `ArgbColours` for parsing `#RRGGBB`, `#AARRGGBB` and dye names. `Bars` renders text progress bars; `ProgressBars` manages named bossbars shown either to everyone or only within a radius, applying audience changes as a delta so a scoped bar does not flicker. `DisplayAnimator` grows block, item and text displays into view and shrinks them away with client-side interpolation, staggered if you like. `ActionBarChannel` keeps an action-bar line up for a set of players instead of letting it fade after three seconds. |
| `map` | Images on maps. `ImageProcessor` fits a picture to a screen (cover, contain or stretch, with colour adjustments) and `TileSlicer` cuts it into 128x128 tiles; `MapImages` wraps both and adds PNG helpers and text cards. `RevisionMapRenderer` draws a tile and redraws only when its revision changes. `MapPool` keeps a screen's map ids stable across restarts through a `MapIdStore` you implement. `MapScreen` spawns the grid of item frames - on a wall or floating in mid-air - and swaps the maps they hold. |
| `entity` | `EntityTags`, group, role and index tags in an entity's persistent data, so the displays and frames a plugin spawns can be found after a restart and orphans removed when what they belonged to is gone. |
| `file` | `SafeFiles`: `resolveWithinRoot` refuses paths that escape a folder, `safeName` makes any string a boring file name, and atomic writes and moves. |
| `mcp` | `McpServer`, a Model Context Protocol server that offers tools to AI assistants such as Claude Code, and `McpHttpHandler`, which puts it on a JDK `HttpServer` path as the Streamable HTTP transport with plain JSON replies. A bearer API key compared in constant time, browser origins refused, a body size cap. `McpTool` (name, description, read-only and destructive hints, availability per request), `McpSchema` for argument schemas, `McpArgs` for typed arguments and `McpResult` for text or structured replies. Stateless: no sessions or event streams. Uses Gson, which Paper bundles. |
| `http` | `ApiClient`, an async JSON client that never throws, with `ConnectionHealth` and a bounded `RetryQueue` for delivery that survives an outage. `Request` / `RequestBuilder` / `Response` are a blocking request builder, API-compatible with ModularEnigma Requests. `SafeDownloader` fetches third-party URLs with SSRF checks on every redirect hop, a streaming size cap and a content-type allow list; `UrlSafety` holds the checks. |
| `vanish` | `VanishStatus`, plugin-agnostic vanish detection via player metadata. `vanish.proxy.ProxyVanishStatus` is the Velocity side (PremiumVanish). |
| `time` | `Durations`, player-facing duration formatting in three shapes: `clock` (`12:34`, `1:02:33`), `human` and `compact`. |
| *(root)* | `ItemBuilder` for quick `ItemStack`s, including persistent-data tagging so a custom item is identified by a tag rather than by a renameable display name, and `ConfigValidator` for checking config values on startup. |

## Quick start

Wire only the modules your plugin uses and delete the rest. Order matters: config before messages
and storage (they may read config values), storage before anything that loads data from it, and
holograms last since they are usually populated from loaded data.

```java
package dev.anchorlight.example;

import dev.anchorlight.stonelib.command.CommandRouter;
import dev.anchorlight.stonelib.config.ConfigManager;
import dev.anchorlight.stonelib.cooldown.CooldownService;
import dev.anchorlight.stonelib.hologram.HologramService;
import dev.anchorlight.stonelib.menu.MenuListener;
import dev.anchorlight.stonelib.message.MessageService;
import dev.anchorlight.stonelib.scheduler.SchedulerService;
import org.bukkit.plugin.java.JavaPlugin;

public class ExamplePlugin extends JavaPlugin {

    private ConfigManager config;
    private MessageService messages;
    private SchedulerService scheduler;
    private CooldownService cooldowns;
    private HologramService holograms;
    private CommandRouter commands;

    @Override
    public void onEnable() {
        this.config = new ConfigManager(this);
        this.messages = new MessageService(this, "messages.yml");
        this.scheduler = new SchedulerService(this);
        this.cooldowns = new CooldownService("example.cooldown.bypass");
        // this.repository = new YamlRepository<>(this, "data.yml", codec, Profile::id, UUID::fromString);
        // this.repository.load();
        this.holograms = new HologramService(this);

        getServer().getPluginManager().registerEvents(new MenuListener(), this);

        this.commands = new CommandRouter(this, "example");
        // commands.register(new ReloadCommand(config, messages));
        getCommand("example").setExecutor((sender, command, label, args) -> commands.dispatch(sender, args));
        getCommand("example").setTabCompleter((sender, command, alias, args) -> commands.tabComplete(sender, args));
    }

    @Override
    public void onDisable() {
        if (scheduler != null) {
            scheduler.cancelAll();
        }
        // if (repository != null) {
        //     repository.save();
        // }
    }
}
```

A sub-command only needs a name and an `execute`; permission, usage, description and tab
completion all have defaults:

```java
public final class ReloadCommand implements SubCommand {

    private final ConfigManager config;
    private final MessageService messages;

    public ReloadCommand(ConfigManager config, MessageService messages) {
        this.config = config;
        this.messages = messages;
    }

    @Override public String getName() { return "reload"; }
    @Override public String getPermission() { return "example.reload"; }

    @Override
    public void execute(CommandSender sender, String[] args) {
        config.reload();
        messages.reload();
        messages.send(sender, "reloaded");
    }
}
```

For plugins with more moving parts, keep `onEnable` / `onDisable` as a short, ordered checklist and
push the construction into private `initializeX()` helpers.

## Guides

### Messages and placeholders

`MessageService.get(key, ...)` uses positional `{0}`, `{1}` placeholders. That is fine for short
messages, but it gets hard to author and re-order once a template carries three or four values.
For those, use the named-placeholder methods, where the template reads the way the message does:

```yaml
# messages.yml
payout: "<green><player></green> earned <gold><points></gold> (balance <balance>)"
```

```java
messages.sendNamed(player, "payout", "player", name, "points", 12, "balance", balance);
```

| Method | Prefix | For |
|---|---|---|
| `get` / `send` | yes | chat messages with positional placeholders |
| `getNamed` / `sendNamed` | yes | chat messages with named placeholders |
| `getNamedUnprefixed` / `sendNamedActionBar` | no | action bars, titles, sidebars |
| `showTitle` | no | a title built from two message keys |
| `raw(key)` | no | the unparsed template, for parsing later |
| `has(key)` | n/a | messages that are optional by design |

`MiniMessages.parse(template, "key", value, ...)` and `MiniMessages.plain(...)` do the same
substitution for strings that are not message keys at all: scoreboard lines, item names, log output.

### Item sprites in messages

A real inventory icon can sit inline in chat, a title, an action bar, a boss bar or a menu title.

**If you know the item when you write the message, you need no StoneLib API at all.** MiniMessage's
`<sprite>` and `<head>` tags are in the default tag set, and both `MessageService` and
`MiniMessages` use a stock MiniMessage instance, so they already work everywhere:

```yaml
# messages.yml
reward: "<green>You found <sprite:\"minecraft:items\":item/diamond_sword>!"
```

**If the item is only known at runtime, build the sprite in code** and pass it as a placeholder
value. Named placeholders accept an already-built `Component`, so there is no new method to learn:

```java
messages.sendNamed(player, "reward", "icon", Sprites.of(drop.getType()));
```

| Call | Gives you |
|---|---|
| `Sprites.of(material)` | the item's sprite, cached |
| `Sprites.of(stack)` | the same, from an `ItemStack`'s type |
| `Sprites.of(atlas, sprite)` | any sprite at all, including your own resource pack's |
| `Sprites.labelled(material)` | sprite, a space, then the item's name in the viewer's language |
| `Sprites.auditPage(page, perPage)` | a page of every material, for checking sprites by eye |

**For icons authored in YAML, opt in to the `<icon:>` tag.** It is not registered globally — that
would be shared mutable state, and would hand the tag to every plugin in the JVM — so a plugin that
wants it passes it to its own `MessageService`:

```java
MessageService messages = new MessageService(this, "messages.yml",
        Sprites.iconResolver(IconOptions.defaults()));
```

```yaml
tier-open: "<gold>Tier open — bring <amount>x <icon:'diamond_sword'>"
```

The argument is a material name, case-insensitive, with or without `minecraft:`. An unknown material
never throws: it degrades to the item's name and logs once at `WARNING`.

`IconOptions` is also the kill switch. `IconOptions.disabled()` makes every sprite fall back to the
item's translated name, so if a client problem ever turns up mid-event you can turn icons off from
your own plugin's config without a StoneLib release and without touching a call site.

Two caveats worth knowing before you lean on this:

- **Blocks are the weak case, and that is vanilla, not StoneLib.** A placeable block's inventory
  icon is a rendered 3D model, not a flat sprite, so the blocks atlas can only give a single face.
  `block/stone` looks right; `block/crafting_table` gives one face of it; `block/oak_stairs` does
  not exist at all. Correct those with an entry in StoneLib's bundled `sprites.yml`.
- **The server cannot check that a sprite exists.** The atlas is entirely client-side, so a wrong
  key throws nothing and logs nothing — it renders as missing-texture checkerboard on the player's
  screen. The only reliable check is looking at it, which is what `Sprites.auditPage` is for: wire
  it behind a `SubCommand` in a consuming plugin and page through it in-game.

### Displaying untrusted text safely

Both placeholder styles substitute values through MiniMessage's `Placeholder.unparsed(...)`, so a
placeholder value can never inject live markup (click and hover events, colours) into a message.
Only the plugin-authored template is ever parsed.

That protects the substitution step. If you build a MiniMessage string yourself by concatenating
untrusted text (a player's typed input, a name from an external API), sanitize it first:

```java
String safeName = UntrustedText.forDisplay(externalApiResponse.displayName(), 40);
Component msg = MiniMessage.miniMessage().deserialize("<yellow>" + safeName + " joined!");
```

`UntrustedText` neutralizes every `<` rather than pattern-matching specific tag names, so an
unrecognised tag cannot slip through, and it strips the legacy `§` marker so old-style colour and
obfuscation codes cannot be applied either. The escaping order matters (escaping `<` before an
existing `\` is itself bypassable); see its Javadoc for details.

### Dialogs for Java and Bedrock players

`FormDialog` reaches Bedrock players without any extra code. When Floodgate is installed, `show`
sends a Geyser player the native equivalent of the same definition, and the same handlers run with
the same `Player` and `FormResponse`:

| Java dialog | Bedrock form |
|---|---|
| `builder(...)` with inputs | a custom form with the same labels, text fields, toggles, sliders and dropdowns |
| `prompt(...)` with two buttons | a two-button modal |
| `prompt(...)` with any other number | a button list, with the `exit` button last |

A Bedrock custom form has one submit button, so the form's cancel handler runs when the player
closes it. `FormResponse.fromBedrock()` tells the two apart, and `raw()` is null for Bedrock.
Pass `bedrock(BedrockForms.none())` to keep a particular dialog Java-only.

```java
FormDialog.prompt(plugin, Component.text("Delete mailbox?"))
        .body(Component.text("This cannot be undone."))
        .button(Component.text("Delete"), player -> mailbox.delete())
        .button(Component.text("Keep"), player -> {})
        .show(player);
```

Add `softdepend: [floodgate]` to your `plugin.yml` so Floodgate enables first.

### Folia

Use `PlatformScheduler` instead of `SchedulerService` in anything that should load on Folia, and
declare `folia-supported: true`. It is built on Paper's regionised schedulers, which Paper also
implements, so one code path serves both. Handlers that act on a *second* entity (the shooter of an
arrow, a duel partner) should wrap that work in `scheduler.runOn(entity, ...)`. It runs
immediately when the caller already owns the entity and hops to its thread otherwise.

### Versioned config migration

`ConfigUpdater` brings a server's config file up to date with the copy bundled in the jar, then
returns it as an ordinary Bukkit `FileConfiguration`.

Copying a resource only when the file is missing never updates an existing file, and merging in
missing keys still cannot **rename** or **remove** one. Put a `config-version` at the top of the
bundled resource and bump it whenever you restructure the file. BoostedYAML then applies the
relocations you declare for every version in between:

```yaml
# config.yml, in the jar
config-version: 2
```

```java
// "old.path" became "new.path" in version 2
ConfigUpdater.update(plugin, "config.yml", UpdaterSettings.builder()
        .setVersioning(new BasicVersioning(ConfigUpdater.VERSION_ROUTE))
        .addRelocation("2", Route.fromString("old.path"), Route.fromString("new.path"))
        .build());
```

With no relocations to declare, `ConfigUpdater.update(plugin, "config.yml")` is enough. It turns on
versioning automatically when the bundled resource declares `config-version`.

- **Adoption is per file.** A resource without `config-version` falls back to a plain merge of
  missing keys. Add the key when you are ready and that file starts being versioned.
- **Reading vs writing.** The update runs through BoostedYAML, which preserves comments and key
  order. To write values back without losing comments, take the `YamlDocument` from
  `ConfigUpdater.document(...)` and save through that.
- **Unversioned files count as version 1.** When the bundled resource has a `config-version` and the
  server's file has none, the file is treated as version 1, so every relocation from 2 onward still
  applies to it.
- **Broken files are left alone.** Use `VersionedConfig` to get this guarantee end to end. A file
  that does not parse is never written, the error is logged with its line and column, and the
  bundled defaults are served until a reload finds it fixed.
- `ConfigManager` and `MultiConfigManager` both update through `ConfigUpdater` on reload.
  `CopyResources.mirror` still works but is deprecated in favour of `ConfigUpdater`.

### MySQL storage

`storage.sql` covers the connection pool and schema; `MySqlRepository` implements the same
`Repository` contract as the YAML and SQLite backends, so call sites do not change.

```yaml
# config.yml
database:
  host: 127.0.0.1
  port: 3306
  name: example
  user: example
  password: "..."
  pool-size: 10
```

```java
ConnectionPool pool = new ConnectionPool(
        DatabaseConfig.fromSection(getConfig().getConfigurationSection("database")), "Example");

new SchemaMigrator(pool, "example")
        .migration(1, "CREATE TABLE IF NOT EXISTS example_profiles (id VARCHAR(36) PRIMARY KEY, data TEXT)")
        .migration(2, "ALTER TABLE example_profiles ADD COLUMN updated_at BIGINT")
        .migrate();
```

Each migration runs once, in order, and is recorded against its owner, so several plugins can
share a database. Close the pool in `onDisable`.

### Cross-server messaging

`MessageBus` is the fast path for telling other backends that something changed. It is not storage.

Plugin messages ride a player's connection, so a message is dropped when no player is online to
carry it, and the proxy can only reach a backend that has one. Delivery is best-effort by design:
keep the database as the source of truth and let a message only ever prompt a re-read. A missed
message then costs a stale cache until the next read, not lost state.

```java
// backend
MessageBus bus = new MessageBus(plugin, "example:sync", config.getString("server-id"));
bus.subscribe("profile-changed", message -> repository.reload(UUID.fromString(message.payload())));
bus.register();
bus.publish("profile-changed", uuid.toString());
```

```java
// Velocity proxy
new ProxyMessageRelay(proxy, logger, "example:sync").register(this);
```

The bus stamps every outgoing message with the sending server's id and ignores messages carrying
its own, so a change never bounces back to the server that made it.

### Request/response over plugin messaging

`PendingRequests` gives a one-way transport replies. Put the request id in your message, send it,
and complete the id when the answer arrives. Unanswered requests fail with a timeout.

```java
PendingRequests<BridgeMessage> pending = new PendingRequests<>(Duration.ofMillis(1500));

CompletableFuture<BridgeMessage> reply = pending.send(id ->
        player.sendPluginMessage(plugin, "example:bridge", codec.encode(new ServerListRequest(id))));

// PluginMessageListener
BridgeMessage message = codec.decode(bytes);
pending.complete(message.requestId(), message);
```

### Regions

```java
RegionIndex<Arena> arenas = new RegionIndex<>(Arena::bounds);
arenas.rebuild(arenaService.all());
RegionTracker<Arena> tracker = new RegionTracker<>(arenas, Arena::id);

// PlayerMoveEvent, on block change
tracker.update(player.getUniqueId(), world, x, y, z).entered().ifPresent(arena -> arena.join(player));
```

Rebuild the index whenever the set of regions changes, and clear the tracker on quit.

### Pictures on maps

A screen is a grid of maps. The image work is plain `java.awt` and belongs off the main thread;
minting map ids and spawning frames must happen on it.

```java
MapPool pool = new MapPool(store, () -> Bukkit.createMap(world).getId()); // store: your MapIdStore
int[] ids = pool.mapIds("lobby", slide, 4, 3);                              // stable across restarts

BufferedImage picture = ImageIO.read(file);                                  // or MapImages.decode(bytes)
scheduler.supplyAsync(
        () -> MapImages.screenTiles(picture, 4, 3, ImageFit.CONTAIN,
                ImageProcessor.Adjustments.MAP_FRIENDLY, "#000000"),
        tiles -> {
            for (int i = 0; i < ids.length; i++) {
                MapView view = Bukkit.getMap(ids[i]);
                view.getRenderers().forEach(view::removeRenderer);
                view.addRenderer(RevisionMapRenderer.fixed(tiles.get(i)));
            }
        });

MapScreen screen = new MapScreen(new EntityTags(plugin, "screen"), "lobby",
        MapScreen.facingViewer(targetBlock, player.getFacing(), 4, 3),
        new MapScreen.Options(true, false, true, true));  // glowing, bordered, floating, saved
screen.adopt();   // pick up frames from before a restart
screen.spawn();   // spawn whatever is missing
screen.show(ids); // switching slides is just show(otherSlideIds)
```

Give every slide its own slot in the pool. Clients cache map contents, so switching slides by
handing the frames another slot's ids is instant, where redrawing the same maps is not.

To download pictures from URLs other people control, use `http.SafeDownloader`: it refuses
private and loopback addresses on every redirect hop, caps the size while streaming and only
accepts the content types you list.

### Animated displays

`DisplayAnimator` animates with Paper's display interpolation, so the client does the tweening.
Spawn collapsed, then appear; the animator waits the one tick the client needs to see a start state.

```java
DisplayAnimator animator = new DisplayAnimator(scheduler);
Transformation full = new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(1, 1, 0.1f), new Quaternionf());

List<BlockDisplay> blocks = new ArrayList<>();
for (Location cell : cells) {
    blocks.add(world.spawn(cell, BlockDisplay.class, d -> {
        d.setBlock(Material.QUARTZ_BLOCK.createBlockData());
        d.setTransformation(DisplayAnimator.collapsed(full, DisplayAnimator.BLOCK_CENTRE));
    }));
}
animator.appearAll(blocks, Collections.nCopies(blocks.size(), full), 10, 12); // 10-tick grow, starts spread over 12

animator.disappearAll(blocks, DisplayAnimator.BLOCK_CENTRE, 8, 12, true);     // shrink, then remove
```

### An MCP server for AI assistants

`McpServer` lets an AI assistant call your plugin's features as tools, over the
[Model Context Protocol](https://modelcontextprotocol.io). Describe each tool, register it, and put
the server on an HTTP path. Throw `McpToolException` to fail with a message the model reads and acts on.

```java
McpServer mcp = McpServer.builder("myplugin", version)
        .title("My Plugin")
        .instructions("Call get_status first. Ask before using tools that change the world.")
        .listener((tool, ok, millis) -> logger.info("[MCP] " + tool + (ok ? "" : " (failed)")))
        .build();

mcp.register(McpTool.builder("give_kit")
        .title("Give a kit")
        .description("Gives a saved kit to an online player.")
        .input(McpSchema.object()
                .string("player", "The player's name", true)
                .choice("kit", "Which kit", true, "starter", "builder")
                .build())
        .destructive()                                    // clients ask before calling
        .availableWhen(() -> config.getBoolean("mcp.kits"))
        .handler(args -> {
            Player p = Bukkit.getPlayerExact(args.string("player"));
            if (p == null) throw new McpToolException("That player is not online.");
            return McpResult.text("Gave " + args.string("kit") + " to " + p.getName() + ".");
        })
        .build());

HttpServer http = HttpServer.create(new InetSocketAddress(8080), 0);
http.createContext("/mcp", McpHttpHandler.builder(mcp)
        .enabledWhen(() -> config.getBoolean("mcp.enabled"))
        .apiKey(() -> config.getString("mcp.apiKey"))
        .build());
http.start();
```

Clients connect with the key as a bearer token, for example
`claude mcp add --transport http myplugin http://host:8080/mcp --header "Authorization: Bearer <key>"`.

Tool handlers run on the HTTP thread. Hop to the main thread for anything that touches the world,
and wait for the result before replying. Mark tools honestly: `readOnly()` for reads, `additive()`
for edits that can be undone, and leave `destructive()` (the default) for anything that deletes data or
changes what players see. The hints are how clients decide when to ask the person first.

### Migrating from ModularEnigma Requests

`Request`, `RequestBuilder` and `Response` are ported from
[ModularSoftAU/Requests](https://github.com/ModularSoftAU/Requests) with the same API. Drop the
`io.github.ModularEnigma:Requests` dependency and change the imports:

```java
import dev.anchorlight.stonelib.http.Request;   // was io.github.ModularEnigma.Request
import dev.anchorlight.stonelib.http.Response;  // was io.github.ModularEnigma.Response

Response response = Request.builder()
        .setURL(baseUrl + "/api/user/create")
        .setMethod(Request.Method.POST)
        .addHeader("x-access-token", token)
        .setRequestBody(json)
        .build()
        .execute();
```

`execute()` blocks, so keep calling it off the main thread, or use `executeAsync()`. Changes from
1.0.x: a POST without a body sends an empty body instead of throwing, headers you add replace the
JSON `Accept`/`Content-Type` defaults instead of duplicating them, exceptions keep their cause, and
`Method` gains `PUT`, `PATCH` and `DELETE`. If you shade StoneLib with an include filter, add
`dev/anchorlight/stonelib/http/Re*` (or `http/**`).

## What's new in 2.5.0

Everything here is additive; nothing breaks:

- New `mcp` module: `McpServer`, `McpTool`, `McpSchema`, `McpArgs`, `McpResult` and
  `McpHttpHandler` for offering plugin features to AI assistants over the Model Context Protocol.
  See [An MCP server for AI assistants](#an-mcp-server-for-ai-assistants).

If you shade StoneLib with an include filter, add `mcp/**` to use it.

## What's new in 2.4.0

Everything here is additive; nothing breaks:

- New `economy` module: `EconomyService`, a safe wrapper around a Vault economy provider
  (optional-by-default availability, boolean withdraw/deposit with failure logging, currency
  formatting). VaultAPI is a `provided` dependency.
- New `storage.ItemCodec`: round-trips an `ItemStack` (or a list of them) through a Base64 string
  using the server's own serializer, so full item metadata survives restarts.
- `RequestBuilder.setTimeout(Duration)`: an optional limit on how long a request waits for the
  response once connected. Without one, only the 10 second connect timeout applies, so a server
  that accepts the connection and never answers blocks `execute()` forever:

  ```java
  Response res = Request.builder()
          .setURL(url)
          .setMethod(Request.Method.GET)
          .setTimeout(Duration.ofSeconds(10))
          .build()
          .execute(); // throws, cause HttpTimeoutException, after 10s
  ```

If you shade StoneLib with an include filter, add `economy/**` and `storage/ItemCodec*` to use
the new modules.

## What's new in 2.3.0

Everything here is additive; nothing breaks. Code shared by PixelPost and Gracewave moved here:

- New `map` module: `ImageProcessor`, `ImageFit`, `TileSlicer`, `MapImages`, `RevisionMapRenderer`,
  `MapPool` with `MapIdStore`, and `MapScreen` for wall-mounted or floating map screens.
- New `entity.EntityTags` and `file.SafeFiles`.
- `display.DisplayAnimator` (grow and shrink animations) and `display.ActionBarChannel` (an action
  bar that does not fade).
- `http.SafeDownloader` and `http.UrlSafety`. `UrlSafety` also blocks `0.0.0.0/8` and the
  carrier-grade NAT range `100.64.0.0/10`, which PixelPost's copy allowed.

If you shade StoneLib with an include filter, add the new packages you use (`map/**`,
`entity/**`, `file/**`; `display/**` and `http/**` gained classes).

## What's new in 2.2.0

Everything here is additive; nothing breaks:

- `scheduler.PlatformScheduler`: Folia-safe scheduling.
- `config.VersionedConfig`: never overwrites a broken file, and `set` preserves comments.
- `ConfigUpdater`: unversioned server files are migrated as version 1, and the migrated version is
  written as a number rather than the string `'2'`.
- New modules: `combat.CombatTagService`, `ownership.*`, `invite.InviteRegistry`,
  `yaml.DebouncedFileWriter`, `update.*`, `bedrock.*` and `message.Buttons`.
- `MessageService`:
  - `MessageService(Supplier<ConfigurationSection>)` reads messages kept in a section of another file;
  - `legacyPercentPlaceholders(true)` accepts `%name%` templates;
  - `prefix()` and `prefixed(Component)` expose the chat prefix.
- `CommandRouter`: `feedback(...)`, `onNoArguments(...)` and `visibleNames(...)`, plus
  `SubCommand.playerOnly()`. Tab completion never returns null.
- `FormDialog`: `prompt(...)` for button dialogs, and every `FormDialog` now sends Bedrock players a
  native form automatically.

Fixes:

- `SchedulerService` no longer keeps finished tasks until `cancelAll()`. One-shots untrack themselves
  after running, so a busy server no longer grows toward `OutOfMemoryError`. `supplyAsync` skips its
  callback if the plugin was disabled meanwhile.
- `CooldownService` sweeps expired entries, so players who never return don't accumulate.
- `FormDialog` callbacks expire after 30 minutes instead of Paper's 12-hour default.

## Migrating from 1.x

2.0.0 contains breaking changes:

- **Package rename.** `dev.anchorlight.StoneLib.*` is now `dev.anchorlight.stonelib.*`. Update your
  imports and any shade relocation patterns.
- **Coordinates.** The JitPack group is now `com.github.AnchorlightDev`.
- **Platform.** StoneLib builds against Paper 26.2 but emits Java 21 bytecode, so it runs on any JVM from 21 up.
  Build with JDK 25, ship for 21: consumers shade StoneLib, and shading copies class files verbatim, so a
  25-targeted build would force every downstream plugin onto a Java 25 server regardless of that plugin's own
  `<release>`. See `<release>21</release>` in `pom.xml`.

## Building from source

Paper 26.2 ships Java 25 class files, so an older JDK cannot read `paper-api` and fails with
`cannot access org.bukkit.*` on every import. Build with JDK 25 (`jitpack.yml` pins `openjdk25`) — that is
about what the compiler must READ, and is independent of the Java 21 bytecode it EMITS:

```shell
mvn clean package
```

This produces `target/StoneLib-2.5.0.jar` and a sources jar, and runs the test suite.

- `paper-api` versions carry a `-stable` qualifier, so a Maven range like `[26.2.build,)` resolves
  to nothing. Pin an exact version.
- Adventure is deliberately **not** pinned. `paper-api` manages it through `adventure-bom`, and
  pinning an older version breaks the Dialog API, which needs a newer `DialogLike`.

---

<p align="center">
  Made by <a href="https://anchorlight.dev">Anchorlight</a>
</p>
