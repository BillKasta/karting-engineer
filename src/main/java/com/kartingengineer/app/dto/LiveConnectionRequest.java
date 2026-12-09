package com.kartingengineer.app.dto;

public record LiveConnectionRequest(

        String url

) {

    @Override
    public String toString() {

        return "LiveConnectionRequest[url=REDACTED]";
    }
}