package me.rerere.rikkahub.ui.pages.imggen

/** Curated image prompt starters. Quality language is descriptive; output resolution is model-dependent. */
internal data class ImagePromptTemplate(
    val title: String,
    val category: String,
    val description: String,
    val prompt: String,
)

internal val imagePromptTemplates = listOf(
    ImagePromptTemplate(
        title = "AAA Fantasy Key Art",
        category = "CINEMATIC · 4K LOOK",
        description = "A premium game-poster scene with a clear hero subject.",
        prompt = "Create original AAA fantasy game key art: [hero] standing before [world/landmark], cinematic low-angle composition, dramatic volumetric light, rich atmospheric depth, intricate handcrafted armor and environment detail, striking silhouette, restrained color palette, premium art direction, crisp focal subject, ultra-detailed 4K finish. No text, no logos, no watermark.",
    ),
    ImagePromptTemplate(
        title = "Neon Megacity",
        category = "SCI-FI · 4K LOOK",
        description = "Rain-slick streets, luminous signage, and cinematic scale.",
        prompt = "Original AAA sci-fi concept art of [subject] in a vast neon megacity at night, rain-slick reflective street, layered signs in the distance, atmospheric haze, cinematic wide shot, realistic materials, intricate environmental storytelling, controlled cyan and amber lighting, filmic contrast, fine detail, 4K-style finish. No readable text, no brands, no watermark.",
    ),
    ImagePromptTemplate(
        title = "Anime Character Portrait",
        category = "ANIME · 4K LOOK",
        description = "Expressive character design with polished anime lighting.",
        prompt = "High-end original anime character portrait of [character], expressive eyes and natural pose, carefully designed outfit, cinematic background tied to [setting], beautiful cel-shaded rendering with painterly light, crisp linework, luminous rim light, polished color design, detailed hair and fabric, premium key visual, 4K-style finish. No text, no logos, no watermark.",
    ),
    ImagePromptTemplate(
        title = "Mythic Shadow Monarch",
        category = "DARK FANTASY · 4K LOOK",
        description = "A mysterious ruler framed by spectral silhouettes.",
        prompt = "Original dark-fantasy character key art: a mysterious shadow monarch in a flowing obsidian cloak, subtle violet light in the eyes, spectral guardians fading into blue mist behind them, moonlit ruins, elegant silhouette, dramatic cinematic lighting, highly detailed costume and atmosphere, premium AAA concept art, sharp focal plane, 4K-style finish. Avoid recognizable franchise characters, text, logos, and watermark.",
    ),
    ImagePromptTemplate(
        title = "Luxury Product Hero",
        category = "STUDIO · 4K LOOK",
        description = "A refined campaign visual for a product or object.",
        prompt = "Premium luxury campaign photograph of [product], sculptural studio set, elegant negative space, precise softbox reflections, tactile material detail, subtle atmospheric depth, sophisticated palette of [colors], editorial composition, photorealistic lighting, crisp edges, high-end commercial art direction, 4K-style finish. Product design remains clean and legible; no added text, logos, or watermark.",
    ),
    ImagePromptTemplate(
        title = "Epic Landscape Matte Painting",
        category = "ENVIRONMENT · 4K LOOK",
        description = "A vast, atmospheric world built for a cinematic reveal.",
        prompt = "Epic original environment concept art of [place] at [time of day], immense foreground-to-background scale, a small traveler for scale, layered mountains and atmospheric perspective, striking natural color, cinematic cloud light, believable geology and architecture, painterly realism, meticulous environmental detail, premium film matte painting, 4K-style finish. No text, logos, or watermark.",
    ),
    ImagePromptTemplate(
        title = "Editorial Fashion Portrait",
        category = "PORTRAIT · 4K LOOK",
        description = "A polished fashion story with natural skin and fabric detail.",
        prompt = "High-end editorial fashion portrait of [subject] wearing [outfit], confident natural pose, refined studio or location backdrop, soft directional key light, realistic skin texture, beautifully rendered fabric, tasteful color grading, artful composition, premium magazine photography, crisp eyes, 4K-style detail. Keep the subject's identity and anatomy natural; no text, brands, or watermark.",
    ),
    ImagePromptTemplate(
        title = "Hand-drawn Caricature",
        category = "ILLUSTRATION · 4K LOOK",
        description = "Warm character exaggeration with clean, lively rendering.",
        prompt = "Charming hand-drawn caricature of [subject], expressive friendly features with gentle tasteful exaggeration, full-body pose, lively silhouette, warm painterly colors, clean ink contours, softly shaded background, professional character illustration, polished details, 4K-style finish. Keep the expression kind and recognizable; no text, logos, or watermark.",
    ),
)
