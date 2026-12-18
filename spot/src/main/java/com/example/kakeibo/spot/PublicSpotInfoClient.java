package com.example.kakeibo.spot;

import java.util.Optional;

public interface PublicSpotInfoClient {
    Optional<PublicSpotInfo> lookup(String name, String area);
}
