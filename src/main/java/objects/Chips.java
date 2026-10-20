package objects;

// ADDED (chips): turns an amount of chips into physical poker chips (1, 5, 10 and 25), so the GUI
// can draw real stacks. The game itself still counts chips as a plain int (Player.getChips()).
//
// The small chips are kept like a real starting stack: up to 10 x 1, 4 x 5 and 2 x 10, the rest
// in 25s. 100 chips -> 10 x 1, 4 x 5, 2 x 10, 2 x 25 (the starting stack at the maximum of 100).
public class Chips {

    public static final int[] VALUES = {1, 5, 10, 25};

    private Chips() {}

    // number of chips of each value, in the order of VALUES: {ones, fives, tens, twentyFives}
    public static int[] breakdown(int amount) {
        if (amount < 0) {
            throw new IllegalArgumentException("Cannot make chips for a negative amount.");
        }
        int rest = amount;

        // 1s: as many as possible up to 10, leaving a multiple of 5
        int ones = rest % 5;
        while (ones + 5 <= Math.min(10, rest)) {
            ones += 5;
        }
        rest -= ones;

        // 5s: up to 4, leaving a multiple of 10
        int fives = (rest / 5) % 2 == 0 ? 4 : 3;
        fives = Math.min(fives, rest / 5);
        rest -= fives * 5;

        // 10s: whatever can't be paid with 25s (10 x tens + 25 x n), usually 0 to 2
        int tens = (rest / 10) % 5;
        rest -= tens * 10;

        int twentyFives = rest / 25;
        return new int[] {ones, fives, tens, twentyFives};
    }
}
