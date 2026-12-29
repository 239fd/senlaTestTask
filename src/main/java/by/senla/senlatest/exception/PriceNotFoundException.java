package by.senla.senlatest.exception;

public class PriceNotFoundException extends RuntimeException {

    public PriceNotFoundException(String symbol) {
        super("No matching prices found for " + symbol + ".");
    }
}
