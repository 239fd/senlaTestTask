package by.senla.senlatest.exception;

public class InsufficientPriceDataException extends RuntimeException {

    public InsufficientPriceDataException() {
        super("At least two price observations are required to calculate a trend.");
    }
}
