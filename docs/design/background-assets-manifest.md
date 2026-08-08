# Scene background asset manifest

PNG source assets live in `docs/design/background-source/`. Flutter packages only the WebP directory `flutter-client/assets/backgrounds/scenes/`; both source and target files below are 1536×1024.

| Source PNG | Runtime WebP | Resolution | PNG bytes | WebP bytes | SHA-256 |
| --- | --- | --- | ---: | ---: | --- |
| lake_house_morning.png | lake_house_morning.webp | 1536×1024 | 2640229 | 244914 | 7f6285e78fc5f3f736bd1a1b47dee00f5342d55ea908d6fd399c8e9ba489b99a |
| lake_house_day.png | lake_house_day.webp | 1536×1024 | 2966660 | 370040 | 2dc91b023c39bfca86fbf39882de677dddc4fb1ca9e8514fbd71330c67f7480e |
| lake_house_sunset.png | lake_house_sunset.webp | 1536×1024 | 2627707 | 270760 | 8c5fa2ecc6e69364a228f85265b20b3a5e37984fa202e6fc13668186f730ed0d |
| lake_house_night.png | lake_house_night.webp | 1536×1024 | 2449961 | 192328 | 22caca7751370e77a98e4cd29568968bfe091de35a1e7ac038a8de7752e17d4a |
| mist_forest_morning.png | mist_forest_morning.webp | 1536×1024 | 2751133 | 279742 | 67a7f0d5bba362a76a13aa074e6841244223418820789178b985dcec1bc90dd3 |
| mist_forest_day.png | mist_forest_day.webp | 1536×1024 | 3295647 | 424950 | 555d2b4552f68736c7a7252621ed323202ccf5e45c1a8230bb1cef2c1be520b4 |
| mist_forest_sunset.png | mist_forest_sunset.webp | 1536×1024 | 2627645 | 287560 | 47dcb5567d4b06e4e13bd5c91054eee4b82e3ddaab86d26a13e213bce3426fb6 |
| mist_forest_night.png | mist_forest_night.webp | 1536×1024 | 2643474 | 257564 | 1a596b04368198900d8a5c32a0848987fa8e7e0fbd4a6938e6295887f4936971 |
| sleep_corner_morning.png | sleep_corner_morning.webp | 1536×1024 | 2542976 | 227410 | d63403abd44cca27d3d129635fd26505741cfb62bb6fcfdb0f6851863ee11416 |
| sleep_corner_day.png | sleep_corner_day.webp | 1536×1024 | 2285839 | 174648 | aefe354988ae7335012aec70cd2208114cb4ecb54bf3f2f73eba559264991347 |
| sleep_corner_sunset.png | sleep_corner_sunset.webp | 1536×1024 | 2379947 | 197006 | 5549df9f22f04503e751fafdd07b1dfec23978e21bb5632514fac5cb881b8a8d |
| sleep_corner_night.png | sleep_corner_night.webp | 1536×1024 | 2193867 | 164224 | bd90ff51687bc35b384010027ed4fb09414780cc85516b76c3c4bf5c0591165f |
| **Total** | **12 WebP** | **1536×1024 each** | **31405085** | **3091146** | **90.16% smaller** |

The selected encoding is `cwebp -q 85`. Full-set comparison: q82 2,657,676 B; q85 3,091,146 B; q88 3,672,182 B. `dwebp` successfully decoded all q85 outputs. A representative source/target pair was additionally checked with `sips` for 1536×1024 dimensions.
