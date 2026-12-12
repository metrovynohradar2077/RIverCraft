# Adventure Journal

`all.png`, `active.png`, `complete.png`, `history.png` и `intro.png` — статические превью. Они используют фоновые текстуры игры, русские строки и примеры состояния. Шрифт и переносы текста в Minecraft определяются клиентом.

`material-atlas.png` создан встроенным инструментом ImageGen. Кадрированные текстуры и спрайты иконок лежат в `src/main/resources/assets/rivercraft/textures/gui/journal/`.

> Single original pixel-art texture atlas for RiverCraft Minecraft 1.20.1 Dark Fantasy maritime quest journal. Landscape 3:2, precise regular 3 columns by 2 rows full-bleed cells, straight boundaries. Top left: very dark desaturated teal-black oak plank grain with subtle slots and hand-worked patina, overhead flat. Top middle: warm tan aged nautical parchment with soft mottled edges, quiet medium-light center for text. Top right: almost black navy leather with gentle antique stitching at edges and subtle grain. Bottom left: decorative embossed bronze maritime corner plate, compass rose, filigree and hammered patina on very dark black teal flat square. Bottom middle: intricate nautical compass rose and chart of unrecognizable imaginary shorelines in luminous deep teal / muted gold on dark oak, no place names. Bottom right: bright but restrained horizontal hammered bronze hardware, natural mottled copper patina, flat. True retro game hand-painted pixel aesthetic aiming at 32–128 px crops. No text, letters, digits, characters, buttons, photographic perspective, white gaps or gradients between cells. This is a material atlas, six independently crop-able square patches, not an interface screenshot.

Превью можно перерисовать через `pwsh -File tools/art/adventure-journal/preview.ps1`.
