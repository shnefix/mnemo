#!/usr/bin/env python3
"""
Writes the content of the "Storytelling with Data" deck (Cole Nussbaumer Knaflic's book, one sub-deck per chapter) from the card sources in
scripts/seed/storytelling/NN.md (format: see book_deck.py).

Run from the repository root:

    python3 scripts/seed/storytelling_book.py

and it rewrites composeApp/src/seedDecks/kotlin/app/mnemo/data/seed/StorytellingBookContent.kt.
"""
from pathlib import Path

from book_deck import generate

generate(Path(__file__).parent / "storytelling", "StorytellingBookContent", "Storytelling with Data", "StorytellingBook", "storytelling_book.py")
