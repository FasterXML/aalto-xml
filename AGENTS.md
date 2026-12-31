# AGENTS.md

This file provides guidance to AI coding agents when working with code in this repository.

## Project

Aalto XML is a high-performance Stax (`javax.xml.stream`) / Stax2 / SAX2 XML processor. Its distinguishing feature is **non-blocking ("async") XML parsing** — input is fed in chunks via `AsyncInputFeeder`, and `XMLStreamReader.next()` can return the sentinel `AsyncXMLStreamReader.EVENT_INCOMPLETE` (value 257) when more bytes are needed instead of blocking on I/O.

The published artifact is `com.fasterxml:aalto-xml` (OSGi bundle). Stax2 API (`org.codehaus.woodstox:stax2-api`) is the only runtime dependency.

## Build / test

Maven wrapper is checked in — use it for all commands so the pinned Maven version is honored.

```bash
./mvnw -B -q -ff -ntp verify          # full build + tests (mirrors CI)
./mvnw -B -ntp test                    # tests only
./mvnw -B -ntp test -Dtest=ClassName   # single test class
./mvnw -B -ntp test -Dtest=ClassName#methodName
./mvnw -B -ntp package -DskipTests     # build the jar (with module-info)
```

JaCoCo runs during `test` and writes `target/site/jacoco/jacoco.xml`. CI matrixes against Java 8, 17, 21, 25; snapshots deploy from the Java 8 leg.

## JDK baseline

As of 1.4.0 the source/target is Java 8 (`java.version` in `pom.xml`). Earlier 1.x lines targeted Java 6 byte code while requiring JDK 8 to build — don't restore old workarounds for that.

## Architecture

All production code is under `com.fasterxml.aalto.*`. Public entry points are the three factory impls discovered via `META-INF/services/`:

- `stax.InputFactoryImpl` — implements both `XMLInputFactory` and `AsyncXMLInputFactory`. `createXMLStreamReader(...)` returns a blocking `StreamReaderImpl`; `createAsyncFor*` returns an `AsyncStreamReaderImpl`.
- `stax.OutputFactoryImpl` — produces `NonRepairingStreamWriter` / `RepairingStreamWriter` (both extend `StreamWriterBase`).
- `stax.EventFactoryImpl` — Stax event API.

The reader side splits into two parallel scanner hierarchies that share name tables, namespace bindings, and config:

- `in/` — **blocking** scanners, bootstrappers, and the shared `ReaderConfig` / `PName` machinery. `PName` instances are interned per-input-factory via `ByteBasedPNameTable` / `CharBasedPNameTable` — this is core to performance, don't allocate `PName` ad hoc.
- `async/` — **non-blocking** scanners (`AsyncByteArrayScanner`, `AsyncByteBufferScanner`, common base `AsyncByteScanner`) driven by `AsyncInputFeeder`. The async scanner returns `EVENT_INCOMPLETE` whenever it runs out of input mid-token; the caller must feed more bytes (or signal `endOfInput()`) and re-call `next()`. Async scanners only handle UTF-8, Latin-1, US-ASCII — they do not auto-detect arbitrary encodings.

`XmlScanner` is the common base of all scanners. `Utf8Scanner` (via `StreamScanner`) handles byte input in UTF-8, Latin-1 and US-ASCII; `ReaderScanner` handles `Reader` input and all other encodings (UTF-16, UTF-32 etc., decoded to chars first).

The writer side mirrors this: `out/` has `XmlWriter` plus encoding-specific subclasses (`Utf8XmlWriter`, `AsciiXmlWriter`, `Latin1XmlWriter`, char-based `CharXmlWriter`). `WName` / `WNameTable` are the output-side analogue of `PName`.

### Changing scanner code

Parsing loops are deliberately hand-inlined and duplicated per scanner, so a parsing fix usually has to be made in **four** places: `ReaderScanner`, `Utf8Scanner`, `AsyncByteArrayScanner` and `AsyncByteBufferScanner`. Check all of them; if a fix is limited to the blocking scanners, say so and file a follow-up issue.

- Blocking scanners generally have paired `finishXxx()` (collect text into `_textBuilder`) and `skipXxx()` (discard) methods; test both by reading and by not reading the token's text. They are not always equally strict: for example, `ReaderScanner.skipComment()` does not validate surrogates but `finishComment()` does.
- Blocking scanners can refill the buffer mid-token: use `loadMoreGuaranteed()` to continue, or `loadAndRetain(n)` for multi-character lookahead.
- Async scanners can run out of input after any byte, so partial progress has to be kept in fields (`_state`, `_pendingInput` etc.). Test with small chunk sizes, including 1 byte, and with both feeders.

### Writer-side validation

`StreamWriterBase` holds the optional Stax2 `XMLValidator` (`_validator`) and the current allowed-content mode (`_vldContent`). Validation hooks fire in this order per element:

1. `validateElementStart(localName, uri, prefix)` — at each `writeStartElement` / `writeEmptyElement` site. The no-namespace overloads live on `StreamWriterBase`; the namespaced ones live on `NonRepairingStreamWriter` and `RepairingStreamWriter._writeStartOrEmpty`.
2. `validateAttribute(localName, uri, prefix, value)` — at each `writeAttribute` site in the two subclasses. The base-class `_writeAttribute(WName, ...)` choke point can't fire this because `WName` carries only prefix+localName, not URI — validate at the public-API call sites where the triple is still available.
3. `validateElementAndAttributes()` — fired from `_closeStartElement` (centralized lazy close) and from the inline empty-close branch in `writeEndElement`. Returns the new `_vldContent`.
4. `validateText(...)` — fired from `writeCharacters` / `writeCData` etc. when `_vldContent == CONTENT_ALLOW_VALIDATABLE_TEXT`.
5. `validateElementEnd(localName, uri, prefix)` — fired from `writeEndElement` for the explicit-end and inline-empty-close paths, and from `_closeStartElement` for `writeEmptyElement`-style self-closing elements. Returns the new `_vldContent` for the parent scope.

Stax2 signature order is `(localName, uri, prefix)` for both `validateElementStart` and `validateElementEnd` — earlier code had the URI and prefix swapped in `validateElementEnd`; mind the order when adding new sites. `validateAttribute` can return a normalized String (or `null` for "use as-is"); the writer substitutes the normalized value when present. `writeTypedAttribute(...)` (the Stax2 typed-attribute path that streams via `AsciiValueEncoder`) materializes the encoder into a String via `StreamWriterBase._encoderToString` only when a validator is attached — without a validator it keeps streaming via `AsciiValueEncoder` directly.

There are no Aalto-supplied validator implementations; users plug in their own or use the Woodstox-provided ones. Writer-side validation tests should obtain a Woodstox-backed `XMLValidationSchema`, attach via `writer.validateAgainst(...)`, and keep Woodstox at `test` scope.

Other packages:

- `sax/` — SAX2 (`SAXParserFactoryImpl`, `SAXParserImpl`) built on top of the blocking scanners.
- `evt/` — Stax event-API layer (`EventReaderImpl`, `EventAllocatorImpl`).
- `dom/` — DOM bridge.
- `io/` — low-level I/O helpers (charset conversion, buffer recyclers).
- `impl/` — shared implementation (errors, config base classes); **not** exported in `module-info`.
- `util/` — generic utilities (symbol tables, etc.).

Top-level classes in `com.fasterxml.aalto` are the async API surface: `AsyncXMLInputFactory`, `AsyncXMLStreamReader`, `AsyncInputFeeder`, `AsyncByteArrayFeeder`, `AsyncByteBufferFeeder`, `AaltoInputProperties`.

## Java module info

`module-info.class` is **not** compiled from sources directly (so the jar can target Java 8 bytecode). Instead the `moditect-maven-plugin` injects it at `package` phase from `src/moditect/module-info.java`. If you add or rename an exported package, update that file — not a generated one.

## Tests

Tests use JUnit 5 and live under `src/test/java` in several top-level packages (not all under `com.fasterxml`): `stream/`, `wstream/`, `async/`, `stax2/`, `in/`, `io/`, `util/`, plus `com/fasterxml/aalto/` (`evt/`, `sax/`). Surefire only runs classes named `*Test` or `Test*`. `manual/` holds reproducers to run by hand.

Known-broken reproducers belong in a `failing/` package (currently for async parser), which Surefire excludes. Don't "fix" them by deleting assertions; move them out once the underlying bug is fixed.

`base/BaseTestCase` is the shared test base class: extend it rather than rolling your own setup.

Woodstox is a `test` dependency used as a reference Stax2 implementation for cross-validation; it must never become a runtime dependency.

## Release notes

User-visible changes go in `release-notes/VERSION` under the in-progress version header (top of file). Format: `#<issue>: <summary>` with optional `(contributed by ...)` line. `release-notes/CREDITS` tracks contributor attribution: add entries for both the reporter and the contributor of a fix.
