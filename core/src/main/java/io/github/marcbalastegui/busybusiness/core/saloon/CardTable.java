package io.github.marcbalastegui.busybusiness.core.saloon;

import java.util.random.RandomGenerator;

/**
 * The card game of the saloon (DESIGN.md 6, the west): a player and three neighbours, one card each, face down. By turns
 * they raise, call or fold, and the highest card of those left takes it all. The house puts in nothing: what one wins,
 * the others lose. It knows nothing of who they are: seat 0 is the player's.
 *
 * <p>Whoever draws it calls {@link #deal}, and then {@link #act} for whose turn it is until {@link #isOver}.
 */
public final class CardTable {
    public static final int SEATS = 4, PLAYER = 0;

    public enum Move { RAISE, CALL, FOLD }

    private final CardTuning tuning;
    /** What each has left, without what they have staked in this hand. */
    private final int[] stack = new int[SEATS];
    private final int[] cards = new int[SEATS], staked = new int[SEATS];
    private final boolean[] live = new boolean[SEATS], acted = new boolean[SEATS], bluffs = new boolean[SEATS];
    private int bet, raised, turn, hand, winner = -1;

    public CardTable(CardTuning tuning) {
        this.tuning = tuning;
        for (int i = 1; i < SEATS; i++) stack[i] = tuning.brings();
    }

    // ---------------------------------------------------------------- between hands

    /** What this seat can still lose: for the player, what is in their pockets; for a neighbour, no more than that is in their purse. */
    public void setStack(int seat, int emeralds) { stack[seat] = Math.max(0, emeralds); }

    public int stack(int seat) { return stack[seat]; }

    /** Hands dealt so far, this one included. */
    public int hand() { return hand; }

    /** Whether there is another hand to play: hands left, and somebody with money to play it against. */
    public boolean canDeal() {
        if (!isOver() && hand > 0 || hand >= tuning.hands() || stack[PLAYER] < tuning.ante()) return false;
        for (int i = 1; i < SEATS; i++) if (stack[i] >= tuning.ante()) return true;
        return false;
    }

    /** Everybody who can puts in the ante and gets a card. The first to speak is another one each hand. */
    public void deal(RandomGenerator random) {
        if (!canDeal()) throw new IllegalStateException("no hand to deal");
        int[] deck = new int[tuning.cards()];
        for (int i = 0; i < deck.length; i++) deck[i] = i + 1;
        for (int i = 0; i < SEATS; i++) {
            int j = i + random.nextInt(deck.length - i), card = deck[j];
            deck[j] = deck[i];
            deck[i] = card;
            live[i] = stack[i] >= tuning.ante();
            acted[i] = false;
            cards[i] = live[i] ? card : 0;
            staked[i] = live[i] ? tuning.ante() : 0;
            stack[i] -= staked[i];
            bluffs[i] = i != PLAYER && live[i] && card <= tuning.low() && random.nextDouble() < tuning.bluffs();
        }
        bet = tuning.ante();
        raised = 0;
        winner = -1;
        turn = hand++ % SEATS;
        if (!live[turn]) next();
    }

    // ---------------------------------------------------------------- the hand

    /** Whose turn it is, or -1 once it is over. */
    public int turn() { return isOver() ? -1 : turn; }

    public boolean isOver() { return hand == 0 || winner >= 0; }

    /** Who took the last hand, or -1 while it goes on. */
    public int winner() { return winner; }

    public boolean isLive(int seat) { return live[seat]; }

    /** 0 for who was not dealt one. */
    public int card(int seat) { return cards[seat]; }

    /** What they have put on the table in this hand, the ante included. */
    public int staked(int seat) { return staked[seat]; }

    public int pot() {
        int sum = 0;
        for (int s : staked) sum += s;
        return sum;
    }

    /** What it costs whose turn it is to stay in. */
    public int owed() { return isOver() ? 0 : bet - staked[turn]; }

    /** The cards are turned up only if more than one is left. */
    public boolean isShown() { return winner >= 0 && lives() > 1; }

    /** Nobody is asked for more than they have: the bet goes no higher than the poorest of those left can follow. */
    public boolean canRaise() {
        if (isOver() || raised >= tuning.raises()) return false;
        for (int i = 0; i < SEATS; i++) if (live[i] && stack[i] < bet + 1 - staked[i]) return false;
        return true;
    }

    /** What each has won or lost with the hand that is over. */
    public int change(int seat) { return (seat == winner ? pot() : 0) - staked[seat]; }

    /** Whose turn it is does this. Raising when it cannot go higher is calling. */
    public void act(Move move) {
        if (isOver()) throw new IllegalStateException("nobody's turn");
        if (move == Move.FOLD) live[turn] = false;
        else {
            if (move == Move.RAISE && canRaise()) {
                bet++;
                raised++;
            }
            int more = bet - staked[turn];
            stack[turn] -= more;
            staked[turn] += more;
        }
        acted[turn] = true;
        if (lives() == 1 || isSettled()) finish();
        else next();
    }

    private int lives() {
        int n = 0;
        for (boolean l : live) if (l) n++;
        return n;
    }

    private boolean isSettled() {
        for (int i = 0; i < SEATS; i++) if (live[i] && (!acted[i] || staked[i] < bet)) return false;
        return true;
    }

    private void next() {
        do turn = (turn + 1) % SEATS; while (!live[turn]);
    }

    private void finish() {
        for (int i = 0; i < SEATS; i++) if (live[i] && (winner < 0 || cards[i] > cards[winner])) winner = i;
        stack[winner] += pot();
    }

    // ---------------------------------------------------------------- the neighbours

    /** Whether the neighbour whose turn it is lets their gesture be seen, this time. */
    public boolean tells(RandomGenerator random) {
        return turn() > PLAYER && random.nextDouble() < (bluffs[turn] ? tuning.tells() : tuning.strays());
    }

    /** Whether this seat is bluffing in this hand. Nobody is told: for the tests and the simulator. */
    public boolean isBluffing(int seat) { return bluffs[seat]; }

    /** What the neighbour whose turn it is does. */
    public Move decide() {
        // A bluff is played just as a good card is.
        if (bluffs[turn] || cards[turn] >= tuning.raisesFrom()) return canRaise() ? Move.RAISE : Move.CALL;
        int owed = owed();
        if (owed == 0) return Move.CALL;
        // Somebody raised, and may mean it: the price of staying in against the chance of having the best card.
        return chance(cards[turn], lives() - 1) > tuning.caution() * owed / (pot() + owed) ? Move.CALL : Move.FOLD;
    }

    /** How likely a card is to be the highest against so many others that nothing is known of. */
    double chance(int card, int others) {
        double p = 1;
        for (int i = 0; i < others; i++) p *= Math.max(0, card - 1.0 - i) / (tuning.cards() - 1.0 - i);
        return p;
    }

    /** The player gets up: they fold, and the others finish the hand by themselves. */
    public void leave(RandomGenerator random) {
        while (!isOver()) act(turn == PLAYER ? Move.FOLD : decide());
    }
}
