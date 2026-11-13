# [![InkyMessage](/.github/assets/Logo.png)](https://github.com/GlowingInk/InkyMessage)
> Adventure API component serializer inspired by [MineDown](https://github.com/Phoenix616/MineDown) 
and [MiniMessage](https://docs.advntr.dev/minimessage/index.html) projects. 
An attempt to make legacy-friendly serializer with modern features.

[JavaDoc](https://repo.glowing.ink/javadoc/snapshots/ink/glowing/inkymessage/latest)

InkyMessage supports legacy format codes, e.g. `&l`, `&6`, `&a`, etc., and `&r` to reset the style.
Hex colors are supported too, both as `&#RRGGBB` and as `&x&R&R&G&G&B&B`.
Besides that, InkyMessage also has a special format for the modern features like interactable chat components.
It's very simple to follow: `&[My special text](key:parameter value)(otherkey:otherparam)`.
Modifiers can also be placed before the text: `&(color:red)(decor:bold)[My special text]`.

Special characters (`&`, `[`, `]`, `(`, `)`, `{`, `}`, `<`, `>` and `\`) can be escaped with a backslash, e.g. `\&cNot red`.
Plain links like `https://example.com` are clickable by default.

## Modifiers
| Key                | Parameter                                                                                                                           | Value                      | Information                                | Example                                                     |
|--------------------|-------------------------------------------------------------------------------------------------------------------------------------|----------------------------|--------------------------------------------|-------------------------------------------------------------|
| `hover`            | Only `text` ATM, can be omitted                                                                                                     | Rich hover text            | Adds hover effect to chat component        | `Stop. &[Hover time](hover:text What a meme)!`              |
| `click`            | `url`, `run`, `suggest`, `copy`, `page`, `file`, `insert` (same as `suggest`, but requires shift-click)                             | Plain action parameters    | Adds click functionality to chat component | `&[Get 100 robux!](click:url https://youtu.be/dQw4w9WgXcQ)` |
| `http`, `https`    | The rest of the URL                                                                                                                 | None                       | Shorthand for `click:url`                  | `&[My website](https://example.com)`                        |
| `decor`            | `bold`, `obfuscated`, `strikethrough`, `underlined`, `italic`                                                                       | `true`, `unset`, `false`   | Forces decorator on the text               | `&cThat's a &[bold](decor:bold) move!`                      |
| `font`             | Namespaced key of a font                                                                                                            | None                       | Changes fonts of a text                    | `Wow, &[almost HD fonts](font:minecraft:uniform)!`          |
| `color`            | [Named color](https://jd.advntr.dev/api/4.20.0/net/kyori/adventure/text/format/NamedTextColor.html) (lower case) or hex (`#123456`) | `pastel` for pastel colors | Colorizes colorless text                   | `&[This text is green](color:green)`                        |
| `color` (gradient) | `spectrum`, `random` or `color1-color2-colorN` (named or hex)                                                                       | `pastel` for pastel colors | Colorizes colorless text with gradient     | `&aLook!&r &[Fancy!](color:spectrum)(decor:bold)`           |

## Placeholders
Placeholders are using similar format: `&{placeholder:ph_parameter}`. Placeholders may also have additional modifiers 
bound to them, which are different from the default ones.

| Key        | Parameter                                                | Information                                                                                                               | Example                                                                                                            |
|------------|----------------------------------------------------------|---------------------------------------------------------------------------------------------------------------------------|--------------------------------------------------------------------------------------------------------------------|
| `lang`     | Translation key                                          | Shows client's translation. Use `arg` (rich, optionally with one-based position `arg:N`) and `fallback` (plain) modifiers | `&4&lDeath>&r &{lang:death.attack.cramming.player}(arg &eSteve)(arg &cChicken Jockey)(fallback Steve died)`        |
| `keybind`  | Keybind name                                             | Shows keybind in client's localization                                                                                    | `Press &{keybind:key.sneak} to crouch!`                                                                            |
| `score`    | Score name and objective                                 | Shows score                                                                                                               | `Steve ate &{score:Steve chickensAte} chickens!`                                                                   |
| `selector` | Selector                                                 | Shows results of selection. Use `separator` (rich) modifier                                                               | `Mobs nearby: &{selector:@e[distance..10]}(separator &e, )`                                                        |
| `newline`  | None                                                     | Line break                                                                                                                | `First line&{newline}Second line`                                                                                  |
| `head`     | Player UUID or name                                      | Shows player head                                                                                                         | `&{head:Notch} Notch joined the game`                                                                              |
| `sprite`   | Sprite key, optionally preceded by atlas key and a space | Shows sprite from an atlas, `minecraft:blocks` by default                                                                 | `&{sprite:block/stone} 64 stone, &{sprite:items item/diamond} 64 diamonds, &{sprite:gui hud/heart/full} 20 hearts` |

## Usage
```java
InkyMessage inky = inkyMessage();
Component text = inky.deserialize("&aHello, &[world](hover:text Hi!)!");
String string = inky.serialize(text);
```
`InkyMessage#with` creates a new instance with additional modifiers, placeholders, symbolic styles (like `&h`) or replacers,
and `InkyMessage#toBuilder` allows to change them completely.
`StandardSymbolicStyles` also provides Bedrock Edition format codes.

Custom placeholders can be added with `InkyMessage#with` or passed to `deserialize` directly:
```java
Component text = inkyMessage().deserialize(
        "Hello, &{name}!",
        placeholder("name", text("Steve"))
);
```

### Optional modifiers
Some modifiers are not included by default and can be added with `InkyMessage#with`:

| Method                                              | Information                                               | Example                       |
|-----------------------------------------------------|-----------------------------------------------------------|-------------------------------|
| `StandardModifiers.repeatModifier()`                | Repeats the text the specified number of additional times | `&[-](repeat:9)`              |
| `StandardModifiers.urlModifier(scheme)`             | Same as `http` and `https`, but for any `scheme://` URL   | `&[Files](ftp://example.com)` |
| `StandardModifiers.callbackModifier(label, action)` | Runs the action when clicked                              | `&[Claim reward](claim)`      |

### Extras
| Artifact                  | Information                                                                                                                            |
|---------------------------|----------------------------------------------------------------------------------------------------------------------------------------|
| `inkymessage-extra-paper` | `PaperPlaceholders.playerPlaceholder(player)`: `&{player:name}`, also `display_name`, `uuid`, `locale` and `locale_tag`                |
| `inkymessage-extra-papi`  | `PapiPlaceholder.builder()`: [PlaceholderAPI](https://github.com/PlaceholderAPI/PlaceholderAPI) expansions, e.g. `&{papi:player_name}` |

## Plans (until 1.0.0 release)
- Shadow color modifier
- Aliases system
- Improve replacements behavior
- Better dynamic Inks
- Better API for marking (de)serializable elements / precise escaping API
## Plans (1.0.0+)
- Better serialization (`Component` to `String`)
- More unit tests

## Get it ![Version](https://img.shields.io/github/v/tag/GlowingInk/InkyMessage?sort=semver&style=flat&label=release)
Versions in dependency sections may be outdated. Check the badge above for the latest one.
### Maven
Add to repositories
```xml
<repository>
    <id>glowing-ink</id>
    <url>https://repo.glowing.ink/releases</url>
    <!-- https://repo.glowing.ink/snapshots for snapshots -->
</repository>
```
Add to dependencies
```xml
<dependency>
    <groupId>ink.glowing.text</groupId>
    <artifactId>inkymessage</artifactId>
    <version>0.13.0</version>
</dependency>
```
### Gradle
```kotlin
repositories {
    maven {
        url = uri("https://repo.glowing.ink/releases")
        // https://repo.glowing.ink/snapshots for snapshots
    }
}

dependencies {
    implementation("ink.glowing.text:inkymessage:0.13.0")
}
```
