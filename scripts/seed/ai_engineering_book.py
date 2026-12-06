#!/usr/bin/env python3
"""
Writes the content of the "AI Engineering" deck (Chip Huyen's book, one sub-deck per chapter)
from the card sources in scripts/seed/ai_engineering/NN.md (format: see book_deck.py).

Run from the repository root:

    python3 scripts/seed/ai_engineering_book.py

and it rewrites composeApp/src/seedDecks/kotlin/app/mnemo/data/seed/AiEngineeringBookContent.kt.
"""
from pathlib import Path

from book_deck import generate

generate(Path(__file__).parent / "ai_engineering", "AiEngineeringBookContent", "AI Engineering", "AiEngineeringBook", "ai_engineering_book.py")
