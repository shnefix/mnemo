#!/usr/bin/env python3
"""
Writes the content of the "Vector Databases: A Practical Introduction" deck (Nitin Borwankar's book, one sub-deck per chapter) from the card sources in
scripts/seed/vector_databases/NN.md (format: see book_deck.py).

Run from the repository root:

    python3 scripts/seed/vector_databases_book.py

and it rewrites composeApp/src/seedDecks/kotlin/app/mnemo/data/seed/VectorDatabasesBookContent.kt.
"""
from pathlib import Path

from book_deck import generate

generate(Path(__file__).parent / "vector_databases", "VectorDatabasesBookContent", "Vector Databases: A Practical Introduction", "VectorDatabasesBook", "vector_databases_book.py")
