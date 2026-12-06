#!/usr/bin/env python3
"""
Writes the content of the "Hands-On Large Language Models" deck (Jay Alammar and Maarten
Grootendorst's book, one sub-deck per chapter) from the card sources in
scripts/seed/hands_on_llm/NN.md (format: see book_deck.py).

Run from the repository root:

    python3 scripts/seed/hands_on_llm_book.py

and it rewrites composeApp/src/seedDecks/kotlin/app/mnemo/data/seed/HandsOnLlmBookContent.kt.
"""
from pathlib import Path

from book_deck import generate

generate(Path(__file__).parent / "hands_on_llm", "HandsOnLlmBookContent", "Hands-On Large Language Models", "HandsOnLlmBook", "hands_on_llm_book.py")
