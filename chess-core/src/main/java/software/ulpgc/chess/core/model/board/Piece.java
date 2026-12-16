package software.ulpgc.chess.core.model.board;

public enum Piece {
	WhitePawn('P'),
	WhiteKnight('N'),
	WhiteBishop('B'),
	WhiteRook('R'),
	WhiteQueen('Q'),
	WhiteKing('K'),
	BlackPawn('p'),
	BlackKnight('n'),
	BlackBishop('b'),
	BlackRook('r'),
	BlackQueen('q'),
	BlackKing('k');

	private final char symbol;

	Piece(char symbol) {
		this.symbol = symbol;
	}

	public char symbol() {
		return symbol;
	}

	public static Piece of(char symbol) {
		for (Piece piece : values())
			if (piece.symbol == symbol) return piece;
		return null;
	}

	public static Piece of(Color color, char symbol) {
		return of(color == Color.White ? Character.toUpperCase(symbol) : Character.toLowerCase(symbol));
	}

	public Color color() {
		return isWhite() ? Color.White : Color.Black;
	}

	public boolean isWhite() {
		return Character.isUpperCase(symbol);
	}

	public boolean isBlack() {
		return !isWhite();
	}

	public boolean isPawn() {
		return this == WhitePawn || this == BlackPawn;
	}

	public boolean isKnight() {
		return this == WhiteKnight || this == BlackKnight;
	}

	public boolean isBishop() {
		return this == WhiteBishop || this == BlackBishop;
	}

	public boolean isRook() {
		return this == WhiteRook || this == BlackRook;
	}

	public boolean isQueen() {
		return this == WhiteQueen || this == BlackQueen;
	}

	public boolean isKing() {
		return this == WhiteKing || this == BlackKing;
	}

}
