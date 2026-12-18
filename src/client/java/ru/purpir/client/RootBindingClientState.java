package ru.purpir.client;

import ru.purpir.network.ModPackets.RootLink;

import java.util.List;

public final class RootBindingClientState {
    private static volatile List<RootLink> links = List.of();

    private RootBindingClientState() {
    }

    public static void setLinks(List<RootLink> entityLinks) {
        links = List.copyOf(entityLinks);
    }

    public static void clear() {
        links = List.of();
    }

    public static List<RootLink> getLinks() {
        return links;
    }
}
