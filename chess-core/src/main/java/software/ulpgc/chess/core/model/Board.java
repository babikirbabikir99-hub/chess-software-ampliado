package software.ulpgc.chess.core.model;

import software.ulpgc.chess.core.model.board.Piece;
import software.ulpgc.chess.core.model.board.Square;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import static software.ulpgc.chess.core.model.board.Piece.*;

public record Board(Map<Square, Piece> pieces) {
	public Board {
		pieces = Map.copyOf(pieces);
	}

	public static Board startingPosition() {
		return new Board(Map.ofEntries(
				Map.entry(Square.of("a1"), WhiteRook),
				Map.entry(Square.of("b1"), WhiteKnight),
				Map.entry(Square.of("c1"), WhiteBishop),
				Map.entry(Square.of("d1"), WhiteQueen),
				Map.entry(Square.of("e1"), WhiteKing),
				Map.entry(Square.of("f1"), WhiteBishop),
				Map.entry(Square.of("g1"), WhiteKnight),
				Map.entry(Square.of("h1"), WhiteRook),
				Map.entry(Square.of("a2"), WhitePawn),
				Map.entry(Square.of("b2"), WhitePawn),
				Map.entry(Square.of("c2"), WhitePawn),
				Map.entry(Square.of("d2"), WhitePawn),
				Map.entry(Square.of("e2"), WhitePawn),
				Map.entry(Square.of("f2"), WhitePawn),
				Map.entry(Square.of("g2"), WhitePawn),
				Map.entry(Square.of("h2"), WhitePawn),
				Map.entry(Square.of("a7"), BlackPawn),
				Map.entry(Square.of("b7"), BlackPawn),
				Map.entry(Square.of("c7"), BlackPawn),
				Map.entry(Square.of("d7"), BlackPawn),
				Map.entry(Square.of("e7"), BlackPawn),
				Map.entry(Square.of("f7"), BlackPawn),
				Map.entry(Square.of("g7"), BlackPawn),
				Map.entry(Square.of("h7"), BlackPawn),
				Map.entry(Square.of("a8"), BlackRook),
				Map.entry(Square.of("b8"), BlackKnight),
				Map.entry(Square.of("c8"), BlackBishop),
				Map.entry(Square.of("d8"), BlackQueen),
				Map.entry(Square.of("e8"), BlackKing),
				Map.entry(Square.of("f8"), BlackBishop),
				Map.entry(Square.of("g8"), BlackKnight),
				Map.entry(Square.of("h8"), BlackRook)
		));
	}

	public Optional<Piece> pieceAt(Square square) {
		return Optional.ofNullable(pieces.get(square));
	}

	public Optional<Square> find(Piece piece) {
		return pieces.entrySet().stream()
				.filter(entry -> entry.getValue() == piece)
				.map(Map.Entry::getKey)
				.findFirst();
	}

	public Board next(Square from, Square to) {
		Piece moving = pieceAt(from).orElseThrow(() -> new IllegalArgumentException("La casilla de origen está vacía."));
		return next(from, to, moving);
	}

	public Board next(Square from, Square to, Piece piece) {
		Map<Square, Piece> pieces = new HashMap<>(this.pieces);
		pieces.remove(from);
		pieces.put(to, piece);
		return new Board(pieces);
	}

	public boolean isPathClear(Square from, Square to) {
		for (Square step = from.towards(to); !step.equals(to); step = step.towards(to)) {
			if (pieces.containsKey(step)) return false;
		}
		return true;
	}

	public Board with(Square square, Piece piece) {
		Map<Square, Piece> pieces = new HashMap<>(this.pieces);
		pieces.put(square, piece);
		return new Board(pieces);
	}

	public Board without(Square square) {
		Map<Square, Piece> pieces = new HashMap<>(this.pieces);
		pieces.remove(square);
		return new Board(pieces);
	}

}
