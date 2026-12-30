package org.telegram.tgnet;

/** A {@link TLEnum} as a {@link TLObject}: the response of a method that returns an enum. */
public final class TLEnumObject<T extends TLEnum> extends TLObject {
    public final T value;

    public TLEnumObject(T value) {
        this.value = value;
    }

    /** @return null for an unknown constructor, as for other objects */
    public static <T extends TLEnum> TLEnumObject<T> TLdeserialize(
        InputSerializedData stream,
        int constructor,
        boolean exception,
        Vector.TLDeserializer<T> deserializer
    ) {
        final T value = deserializer.deserialize(stream, constructor, exception);
        return value != null ? new TLEnumObject<>(value) : null;
    }

    @Override
    public String getName() {
        return value.name();
    }

    @Override
    public void serializeToStream(OutputSerializedData stream) {
        value.serializeToStream(stream);
    }
}
