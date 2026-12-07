#!/usr/bin/env python3
"""
Writes the content of the "RAG with Python Cookbook" deck (Dominik Polzer's book, one sub-deck per chapter) from the card sources in
scripts/seed/rag_cookbook/NN.md (format: see book_deck.py).

Run from the repository root:

    python3 scripts/seed/rag_cookbook_book.py

and it rewrites composeApp/src/seedDecks/kotlin/app/mnemo/data/seed/RagCookbookBookContent.kt.
"""
from pathlib import Path

from book_deck import generate

generate(Path(__file__).parent / "rag_cookbook", "RagCookbookBookContent", "RAG with Python Cookbook", "RagCookbookBook", "rag_cookbook_book.py")
