# Reverse Engineering: Create & Steam 'n' Rails (MC 1.20.1 Fabric) — Narrow-Gauge ke Standard-Gauge

Dokumen ini dihasilkan dari inspeksi bytecode (`javap -cp`) pada:
- `versions/CSTMGames' Creative Tendencies 1.5.2/mods/Steam_Rails-1.6.4+fabric-mc1.20.1.jar`
- `versions/CSTMGames' Creative Tendencies 1.5.2/mods/create-fabric-0.5.1-f-build.1417+mc1.20.1.jar`
- Sampel data save: `versions/CSTMGames' Creative Tendencies 1.5.2/saves/Nyepur lagi 2 (1)`

---

## 1. Arsitektur Material & Blok Rel

### 1.1 Create (`AllBlocks`, `TrackMaterial`)
- Rel standar Create: blok `create:track` (`AllBlocks.TRACK`), material `create:andesite` (`TrackMaterial.ANDESITE`).
- Bogey standar Create (`AllBogeyStyles.STANDARD`, ID `create:standard`):
  - `BogeySizes.SMALL` -> `create:small_bogey` (`AllBlocks.SMALL_BOGEY`)
  - `BogeySizes.LARGE` -> `create:large_bogey` (`AllBlocks.LARGE_BOGEY`)

### 1.2 Steam 'n' Rails (`CRTrackMaterials`, `CRBlocks`)
- Tipe gauge didefinisikan di `CRTrackMaterials$CRTrackType`:
  - `NARROW_GAUGE` (`railways:narrow_gauge`)
  - `WIDE_GAUGE` (`railways:wide_gauge`)
  - `MONORAIL` (`railways:monorail`)
  - `UNIVERSAL` (`railways:universal`)
- Aturan penamaan `CRTrackMaterials.narrowVariant(TrackMaterial base)`:
  - Jika `base.id.getNamespace() == "railways"`: `railways:<path>_narrow`
  - Jika namespace lain (mis. `create:andesite`): `railways:<ns>_<path>_narrow` (contoh: `railways:create_andesite_narrow`)
  - Mapping balik di runtime: `CRTrackMaterials.getBaseFromNarrow(TrackMaterial)` via `NARROW_GAUGE_REVERSE`.
- Aturan penamaan blok rel di `CRBlocks.NARROW_GAUGE_TRACKS`:
  - `railways:track_<material.resourceName()>`
  - Contoh pemetaan konversi Narrow -> Standard:
    - `railways:track_oak_narrow` -> `railways:track_oak` (`Material`: `railways:oak_narrow` -> `railways:oak`)
    - `railways:track_spruce_narrow` -> `railways:track_spruce` (`Material`: `railways:spruce_narrow` -> `railways:spruce`)
    - `railways:track_tieless_narrow` -> `railways:track_tieless` (`Material`: `railways:tieless_narrow` -> `railways:tieless`)
    - `railways:track_create_andesite_narrow` -> `create:track` (`Material`: `railways:create_andesite_narrow` -> `create:andesite`)
  - Blockstate properties `TrackBlock` sama (`shape`, `turn`, `waterlogged`).

---

## 2. Buffer, Bogey, Casing, & Crossing

### 2.1 Track Buffer (`CRBlocks.TRACK_BUFFER` vs `TRACK_BUFFER_NARROW`)
- Narrow: `railways:buffer_narrow` (`NarrowTrackBufferBlock`, turunan `WoodVariantTrackBufferBlock`)
  - `STYLE` (`NarrowTrackBufferBlock$Style`): `standard`, `mono`
- Standard: `railways:buffer` (`StandardTrackBufferBlock`, turunan `WoodVariantTrackBufferBlock`)
  - `STYLE` (`StandardTrackBufferBlock$Style`): `standard`, `short`
- BlockEntity ID keduanya sama (`railways:track_buffer_wood_variant` dengan key `Material`, `TargetTrack`, `TargetDirection`, `Id`, `Ortho`, `PrevAxis`).
- **Aturan konversi:** `railways:buffer_narrow` -> `railways:buffer`; jika property `style == "mono"`, wajib dipetakan ke `"standard"` (properti `facing` & `waterlogged` dipertahankan).

### 2.2 Bogey & Style (`CRBlocks`, `CRBogeyStyles`, `NarrowGaugeBogeyBlock`)
- `NarrowGaugeBogeyBlock` (`com.railwayteam.railways.content.custom_bogeys.blocks.narrow.NarrowGaugeBogeyBlock`):
  - `getTrackType(BogeyStyle)` mengembalikan `CRTrackType.NARROW_GAUGE`.
  - `getConnectorAnchorOffset()` berbeda dari standar (`y=0.21875`, `z=1.0` atau `1.1875`).
- Mapping `CRBogeyStyles`:
  - `railways:narrow_default` (`NARROW_DEFAULT`):
    - `SMALL` -> `railways:narrow_small_bogey` (`CRBlocks.NARROW_SMALL_BOGEY`)
    - `LARGE` -> `railways:narrow_scotch_bogey` (`CRBlocks.NARROW_SCOTCH_BOGEY`)
  - `railways:narrow_double_scotch` (`NARROW_DOUBLE_SCOTCH`):
    - `LARGE` -> `railways:narrow_double_scotch_bogey` (`CRBlocks.NARROW_DOUBLE_SCOTCH_BOGEY`)
  - `STYLES_TO_STANDARD_GAUGE`: `NARROW_DOUBLE_SCOTCH` -> `create:standard`; `NARROW_DEFAULT` terhubung ke `create:standard` via `STYLES_FOR_GAUGES`.
- **Aturan konversi bogey (Standard):**
  - `railways:narrow_small_bogey` -> `create:small_bogey`, `BogeyStyle` -> `create:standard`
  - `railways:narrow_scotch_bogey` -> `create:large_bogey`, `BogeyStyle` -> `create:standard`
  - `railways:narrow_double_scotch_bogey` -> `create:large_bogey`, `BogeyStyle` -> `create:standard`
  - Pertahankan `axis` (`x`/`z`) dan `UpsideDown`.

### 2.3 Casing & Generic Crossing
- `MixinTrackBlockEntity`: menyimpan `TrackCasing` (ID blok slab) dan `AlternateModel` (boolean).
- `MixinBezierConnection`: menyimpan `Casing` dan `ShiftDown` di dalam entri `BezierConnection`. Tidak spesifik *narrow*, cukup dipertahankan saat edit NBT.
- `GenericCrossingBlockEntity`: menyimpan `PrimaryMaterial` dan `SecondaryMaterial` (ResourceLocation string). Wajib ikut dipetakan jika ditemukan.

---

## 3. Skema Persistensi World & Validasi Runtime

### 3.1 Chunk Region (`region/*.mca`, `dimensions/*/*/region/*.mca`)
1. `sections[].block_states.palette[]`:
   - `Name`: `railways:track_*_narrow`, `railways:buffer_narrow`, `railways:narrow_*_bogey`.
2. `block_entities[]`:
   - `id == "create:track"`: `Connections[].Material` (string material ID, mis. `"railways:oak_narrow"`).
   - `id` bogey (`AbstractBogeyBlockEntity`): `BogeyData.BogeyStyle` (mis. `"railways:narrow_default"`).
   - `id` generic crossing: `PrimaryMaterial`, `SecondaryMaterial`.
   - Item dalam container (`Items[]` di chest/barrel/hopper) jika menyimpan item rel/buffer/bogey *narrow*.

### 3.2 Graf & Kereta Global (`data/create_tracks.dat`)
Struktur root NBT `data`:
1. `RailGraphs[]`:
   - `Nodes[].Connections[].EdgeData.Material`: string material ID (`"railways:oak_narrow"`, dll).
   - `Points`: berisi `railways:buffer` (sama untuk narrow & standard), `create:signal`, `create:station`, dll.
2. `Trains[]`:
   - `Carriages[].FirstBogey` & `SecondBogey` (opsional):
     - `Type`: ID blok bogey (`"railways:narrow_double_scotch_bogey"`, dll).
     - `BogeyData.BogeyStyle`: ID style (`"railways:narrow_double_scotch"`, `"railways:narrow_default"`).
   - `Carriages[].Entity.Contraption.Blocks.Palette[]`:
     - Menyimpan blok bogey yang terakit dalam contraption kereta (`Name`: `"railways:narrow_*_bogey"`), serta potensi blok/container di dalam gerbong.

### 3.3 Entitas & Data Pemain
- `entities/*.mca`: item drop / item frame / entitas contraption yang membawa ID `railways:*narrow*`.
- `playerdata/*.dat` & `level.dat` (`Data.Player`): inventory/enderchest pemain yang menyimpan item `railways:track_*_narrow`, `railways:buffer_narrow`, atau `railways:narrow_*_bogey`.

### 3.4 Batasan & Risiko Teknis
1. **Validasi `TrackType` (`MixinCarriage.railways$isIncompatible`):** Kereta memeriksa kecocokan `TrackMaterial.trackType` vs `AbstractBogeyBlock.getTrackType(BogeyStyle)`. Konversi parsial (hanya rel atau hanya kereta) akan membuat kereta tidak bisa jalan.
2. **Kurva Tajam (`MixinTrackPlacement.modifiedCurvesForGauges`):** Steam 'n' Rails menskalakan batas kelengkungan *narrow-gauge* sebesar `0.5d`. Kurva *narrow* yang sudah terpasang tetap bisa tersimpan setelah dikonversi menjadi *standard*, tetapi bisa lebih tajam dari batas penempatan manual standar dan berisiko *visual clipping* pada gerbong panjang.

---

## 4. Hasil Audit Data Save `saves/Nyepur lagi 2 (1)`

| Lokasi | Temuan Narrow-Gauge | Jumlah |
|---|---|---|
| `data/create_tracks.dat` (`RailGraphs`: 17) | `EdgeData.Material = railways:oak_narrow` | 2528 |
| | `EdgeData.Material = railways:spruce_narrow` | 20 |
| | `EdgeData.Material = railways:tieless_narrow` | 12 |
| `data/create_tracks.dat` (`Trains`: 6) | `FirstBogey`/`SecondBogey`: `narrow_double_scotch_bogey` (`narrow_double_scotch`) | 5 |
| | `FirstBogey`/`SecondBogey`: `narrow_small_bogey` (`narrow_default`) | 4 |
| | `FirstBogey`/`SecondBogey`: `narrow_scotch_bogey` (`narrow_default`) | 2 |
| | `Contraption.Blocks.Palette`: `narrow_double_scotch_bogey` / `narrow_scotch_bogey` / `narrow_small_bogey` | 3 / 1 / 2 |
| `region/*.mca` | Palette `railways:track_oak_narrow` | 1037 entri |
| | Palette `railways:buffer_narrow` (semua `style=standard`) | 12 entri |
| | Palette `railways:track_spruce_narrow` / `track_tieless_narrow` | 5 / 3 entri |
| | `create:track` BE dgn string `narrow` (`Connections[].Material`) | 376 BE (428 hit) |
| | `GenericCrossing` BE dgn `narrow` | 0 |
| `entities/*.mca` | `minecraft:item` `railways:track_oak_narrow` | 1 |
| `playerdata/` & `level.dat` | Item inventory `railways:track_oak_narrow` | Ada |
| `dimensions/` & `schematics/` | Entri `narrow` | 0 |
