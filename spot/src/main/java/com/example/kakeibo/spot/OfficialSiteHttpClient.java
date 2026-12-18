package com.example.kakeibo.spot;

import java.util.Optional;

public interface OfficialSiteHttpClient {
    Optional<String> robotsTxt(String origin);
    Optional<FetchedSitePage> fetch(String url);
}
