package org.ikigaidigital.application;

/** Raised when a balance update is requested while another one is still running. */
public class UpdateAlreadyInProgressException extends RuntimeException {

    public UpdateAlreadyInProgressException() {
        super("A balance update is already in progress");
    }
}
