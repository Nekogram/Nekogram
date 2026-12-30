package org.telegram.tgnet;

public abstract class TLMethod<T extends TLObject> extends TLObject {

    /** Name of the method in the TL scheme (`messages.getHistory`), for the logs: R8 renames the generated classes. */
    @Override
    public abstract String getName();

    abstract public T deserializeResponseT(InputSerializedData stream, int constructor, boolean exception);

    @Override
    public String toString() {
        return getName() + "@" + Integer.toHexString(hashCode());
    }
}
