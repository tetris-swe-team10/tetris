# Bundled font

- Family: **Noto Sans KR** (Korean regional subset)
- Weights: Regular and Bold, static OTF files; unmodified upstream binaries
- Upstream release: `Sans2.004`, https://github.com/notofonts/noto-cjk/tree/Sans2.004/Sans/SubsetOTF/KR
- Font license: SIL Open Font License 1.1; see `OFL.txt` and the copyright metadata embedded in each OTF.
- Regular SHA-256: `69975a0ac8472717870aefeab0a4d52739308d90856b9955313b2ad5e0148d68`
- Bold SHA-256: `5a6ceb287ed2fc6cfc6213144ebea68cbd94b20fc9eb873d8486493bf02d9bda`

`AppFonts.apply()` registers both resources and attaches `fonts.css` before a screen is styled. UI CSS uses the single family `Noto Sans KR`; Canvas text uses `AppFonts.bold()`. No font installation or runtime network connection is required. This standardizes font resources across platforms, though OS rasterization and monitor color reproduction may still differ slightly.

# V13 진격풍 글꼴 (demo-main)

Figma V13 시안의 글꼴. 모두 SIL Open Font License 1.1이며 Reserved Font Name이 없다. 출처는 https://github.com/google/fonts 의 `ofl/` 폴더(2026-11-27 내려받음).

| 용도 | 파일 | 출처 | SHA-256 |
| --- | --- | --- | --- |
| 큰 제목 | `EastSeaDokdo-Regular.ttf` | `ofl/eastseadokdo` 원본 그대로 | `8cebb39d375134fdbcedef9bf4ec4f6c3f02c39ed0aacd6e83f7a0f435e593b2` |
| 소제목·버튼 | `Hahmlet-Black.ttf` | `ofl/hahmlet`의 `Hahmlet[wght].ttf`에서 wght=900 고정 인스턴스를 만든 파일* | `b8568bfee6bc7d5117588c3ee54f5a684f7b750bf82ec7c8c9cfbb0283572992` |
| 영문·숫자 | `Cinzel-Black.ttf` | `ofl/cinzel`의 `Cinzel[wght].ttf`에서 wght=900 고정 인스턴스를 만든 파일* | `5c1992a4205bf46a0c8aca3cbd56024f204bfb0929a22f68dd4961665459385c` |

\* JavaFX는 가변 글꼴의 기본 굵기(400)만 읽으므로, fontTools `varLib.instancer`로 wght=900만 고정했다. 글자 모양 외 다른 수정은 없다. 라이선스 전문: `OFL-EastSeaDokdo.txt`, `OFL-Hahmlet.txt`, `OFL-Cinzel.txt`.
