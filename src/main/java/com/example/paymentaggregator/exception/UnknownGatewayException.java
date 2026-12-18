package com.example.paymentaggregator.exception;

import java.util.Collection;

public class UnknownGatewayException extends RuntimeException {

    public UnknownGatewayException(String gateway, Collection<String> validGateways) {
        super("Unknown gateway '" + gateway + "'. Valid gateways are: " + String.join(", ", validGateways));
    }
}
