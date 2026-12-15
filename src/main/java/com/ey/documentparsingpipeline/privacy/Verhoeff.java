package com.ey.documentparsingpipeline.privacy;

public final class Verhoeff {
    private static final int[][] MULTIPLICATION_TABLE = {{0, 1, 2, 3, 4, 5, 6, 7, 8, 9}, {1, 2, 3, 4, 0, 6, 7, 8, 9, 5}, {2, 3, 4, 0, 1, 7, 8, 9, 5, 6}, {3, 4, 0, 1, 2, 8, 9, 5, 6, 7}, {4, 0, 1, 2, 3, 9, 5, 6, 7, 8}, {5, 9, 8, 7, 6, 0, 4, 3, 2, 1}, {6, 5, 9, 8, 7, 1, 0, 4, 3, 2}, {7, 6, 5, 9, 8, 2, 1, 0, 4, 3}, {8, 7, 6, 5, 9, 3, 2, 1, 0, 4}, {9, 8, 7, 6, 5, 4, 3, 2, 1, 0}};
    private static final int[][] PERMUTATION_TABLE = {{0, 1, 2, 3, 4, 5, 6, 7, 8, 9}, {1, 5, 7, 6, 2, 8, 3, 0, 9, 4}, {5, 8, 0, 3, 7, 9, 6, 1, 4, 2}, {8, 9, 1, 6, 0, 4, 3, 5, 2, 7}, {9, 4, 5, 3, 1, 2, 6, 8, 7, 0}, {4, 2, 8, 6, 5, 7, 3, 9, 0, 1}, {2, 7, 9, 3, 8, 0, 6, 4, 1, 5}, {7, 0, 4, 6, 9, 1, 3, 2, 5, 8}};
    private Verhoeff() {
    }

    public static boolean isValid(String digits) {
        int checksum = 0;
        int[] reversedDigits = new int[digits.length()];
        for (int digitIndex = 0; digitIndex < digits.length(); digitIndex++) {
            char digit = digits.charAt(digits.length() - 1 - digitIndex);
            if (digit < '0' || digit > '9') return false;
            reversedDigits[digitIndex] = digit - '0';
        }
        for (int digitIndex = 0; digitIndex < reversedDigits.length; digitIndex++)
            checksum = MULTIPLICATION_TABLE[checksum][PERMUTATION_TABLE[digitIndex % 8][reversedDigits[digitIndex]]];
        return checksum == 0;
    }
}
