# genes

Genes, names and looks: `randomGenes`, `inheritGenes`, `makeName` and `appearanceKeys`. The numbers are in `GeneRates`.

| | |
|---|---|
| Holds | `Genes`, the founder and child rules, the name rules and the look bands; `GeneRates` (the numbers) |
| May use | `contracts` (`Rng`, `Tol`); `assets/data/names.json`, which `:core` packs |
| Spec | [04-humans](../../../../../../../../../docs/spec/04-humans.md), [03-life](../../../../../../../../../docs/spec/03-life.md) (3.4, tolerances) |
| Built by | B7 |
| Test with | `./gradlew :core:test` (`GenesTest`, `NamesTest`) |

## Good to know
- Every draw comes from the `Rng` that the caller gives, in a fixed order, so the same stream gives the same people.
- Founders: traits and looks are normal(0.5, 0.15) clamped to 0 to 1 (looks are not given a rule in 4.2; this is the same as traits). Maximum age is normal(120, 5) clamped to 108 to 132. Tolerances start at their values in 4.2, each moved by normal(0, 0.1), except oxygen minimum, which is exactly 3 and is not drawn (ruling from the overseer; 4.2 gives it a ±0.1 move). That makes 19 random numbers per founder, as 4.1 says.
- Children: traits and looks are the parents' average plus normal(0, 0.08), clamped to 0 to 1. Maximum age is the average plus normal(0, 3), clamped to 108 to 132. Tolerances follow 3.4 (at most 0.2 from the average), except oxygen minimum, which stays 3.
- "No two people share a gene set" (4.1) is for the code that creates people. These functions only draw.
- `makeName` takes a `taken` check. It tries a name of two or three syllables, then "<name> of <parent>", then "<name> 2", "<name> 3", and so on. The parent is named by the parent's first name only: the text before " of " and without a trailing number, so names never chain.
- `assets/data/names.json` has 40 openings, 30 middles and 30 endings. Every part is one syllable (at most two consonants, one vowel, at most two consonants), so a name is two or three syllables. Endings start with a consonant, so no two vowels meet at a join. The test checks every combination the lists can make (37,200) for crude words, slurs, diseases, well-known fictional names and doubled vowels. The lists were also read by hand, about 400 sample names.
- `appearanceKeys` returns keys, not sentences (`:core` makes no sentences). One key per look, in the order skin, hair colour, hair curl, eye colour, height, build. Each key is the look and its band, such as `height_tall`. A look is in one of three bands: thirds of 0 to 1.

**Status:** done for B7. The rule about equal gene sets is left to the code that creates people.
