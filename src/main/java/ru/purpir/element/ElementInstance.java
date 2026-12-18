package ru.purpir.element;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.Optional;
import java.util.UUID;

public record ElementInstance(Element element, int remainingTicks, Optional<UUID> source) {
    public ElementInstance(Element element, int remainingTicks) {
        this(element, remainingTicks, Optional.empty());
    }

    public static final Codec<ElementInstance> CODEC = RecordCodecBuilder.create(instance ->
        instance.group(
            Codec.STRING.fieldOf("element").forGetter(e -> e.element().getId()),
            Codec.INT.fieldOf("remaining_ticks").forGetter(ElementInstance::remainingTicks),
            Codec.STRING.xmap(UUID::fromString, UUID::toString).optionalFieldOf("source").forGetter(ElementInstance::source)
        ).apply(instance, (id, ticks, source) -> {
            Element element = Element.byId(id);
            if (element == null) {
                throw new IllegalArgumentException("Unknown element: " + id);
            }
            return new ElementInstance(element, ticks, source);
        })
    );

    public ElementInstance {
        if (element == null) {
            throw new IllegalArgumentException("Element cannot be null");
        }
    }
}
