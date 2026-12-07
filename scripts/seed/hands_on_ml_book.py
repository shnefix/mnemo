#!/usr/bin/env python3
"""
Writes the content of the "Hands-On Machine Learning with Scikit-Learn and PyTorch" deck (Aurélien Géron's book, one sub-deck per chapter) from the card sources in
scripts/seed/hands_on_ml/NN.md (format: see book_deck.py).

Run from the repository root:

    python3 scripts/seed/hands_on_ml_book.py

and it rewrites composeApp/src/seedDecks/kotlin/app/mnemo/data/seed/HandsOnMlBookContent.kt.
"""
from pathlib import Path

from book_deck import generate

generate(Path(__file__).parent / "hands_on_ml", "HandsOnMlBookContent", "Hands-On Machine Learning with Scikit-Learn and PyTorch", "HandsOnMlBook", "hands_on_ml_book.py")
