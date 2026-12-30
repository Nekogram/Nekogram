package org.telegram.tgnet.tl;

import org.telegram.tgnet.InputSerializedData;
import org.telegram.tgnet.OutputSerializedData;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.Vector;
import org.telegram.tlgen.*;

import java.util.ArrayList;

public class TL_stats {
    public static class TL_broadcastRevenueStats extends TLObject {
        public static final int constructor = 0x5407e297;

        public TLGen_StatsGraph top_hours_graph;
        public TLGen_StatsGraph revenue_graph;
        public TLRPC.BroadcastRevenueBalances balances;
        public double usd_rate;

        public static TL_broadcastRevenueStats TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
            final TL_broadcastRevenueStats result = TL_broadcastRevenueStats.constructor != constructor ? null : new TL_broadcastRevenueStats();
            return TLdeserialize(TL_broadcastRevenueStats.class, result, stream, constructor, exception);
        }


        @Override
        public void readParams(InputSerializedData stream, boolean exception) {
            top_hours_graph = TLGen_StatsGraph.TLdeserialize(stream, stream.readInt32(exception), exception);
            revenue_graph = TLGen_StatsGraph.TLdeserialize(stream, stream.readInt32(exception), exception);
            balances = TLRPC.BroadcastRevenueBalances.TLdeserialize(stream, stream.readInt32(exception), exception);
            usd_rate = stream.readDouble(exception);
        }

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            top_hours_graph.serializeToStream(stream);
            revenue_graph.serializeToStream(stream);
            balances.serializeToStream(stream);
            stream.writeDouble(usd_rate);
        }
    }

    public static class TL_broadcastRevenueWithdrawalUrl extends TLObject {
        public static final int constructor = 0xec659737;

        public String url;

        public static TL_broadcastRevenueWithdrawalUrl TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
            final TL_broadcastRevenueWithdrawalUrl result = TL_broadcastRevenueWithdrawalUrl.constructor != constructor ? null : new TL_broadcastRevenueWithdrawalUrl();
            return TLdeserialize(TL_broadcastRevenueWithdrawalUrl.class, result, stream, constructor, exception);
        }

        @Override
        public void readParams(InputSerializedData stream, boolean exception) {
            url = stream.readString(exception);
        }

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeString(url);
        }
    }

    public static class BroadcastRevenueTransaction extends TLObject {
        public static BroadcastRevenueTransaction TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
            BroadcastRevenueTransaction result = null;
            switch (constructor) {
                case TL_broadcastRevenueTransactionProceeds.constructor:
                    result = new TL_broadcastRevenueTransactionProceeds();
                    break;
                case TL_broadcastRevenueTransactionWithdrawal.constructor:
                    result = new TL_broadcastRevenueTransactionWithdrawal();
                    break;
                case TL_broadcastRevenueTransactionRefund.constructor:
                    result = new TL_broadcastRevenueTransactionRefund();
                    break;
            }
            return TLdeserialize(BroadcastRevenueTransaction.class, result, stream, constructor, exception);
        }
    }

    public static class TL_broadcastRevenueTransactionProceeds extends BroadcastRevenueTransaction {
        public static final int constructor = 0x557e2cc4;

        public long amount;
        public int from_date;
        public int to_date;

        @Override
        public void readParams(InputSerializedData stream, boolean exception) {
            amount = stream.readInt64(exception);
            from_date = stream.readInt32(exception);
            to_date = stream.readInt32(exception);
        }

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt64(amount);
            stream.writeInt32(from_date);
            stream.writeInt32(to_date);
        }
    }

    public static class TL_broadcastRevenueTransactionWithdrawal extends BroadcastRevenueTransaction {
        public static final int constructor = 0x5a590978;

        public int flags;
        public boolean pending;
        public boolean failed;
        public long amount;
        public int date;
        public String provider;
        public int transaction_date;
        public String transaction_url;

        @Override
        public void readParams(InputSerializedData stream, boolean exception) {
            flags = stream.readInt32(exception);
            pending = hasFlag(flags, 1);
            failed = hasFlag(flags, 4);
            amount = stream.readInt64(exception);
            date = stream.readInt32(exception);
            provider = stream.readString(exception);
            if (hasFlag(flags, 2)) {
                transaction_date = stream.readInt32(exception);
                transaction_url = stream.readString(exception);
            }
        }

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            flags = pending ? (flags | 1) : (flags & ~1);
            flags = failed ? (flags | 1) : (flags & ~1);
            stream.writeInt64(amount);
            stream.writeInt32(date);
            stream.writeString(provider);
            if (hasFlag(flags, 2)) {
                stream.writeInt32(transaction_date);
                stream.writeString(transaction_url);
            }
        }
    }

    public static class TL_broadcastRevenueTransactionRefund extends BroadcastRevenueTransaction {
        public static final int constructor = 0x42d30d2e;

        public long amount;
        public int from_date;
        public String provider;

        @Override
        public void readParams(InputSerializedData stream, boolean exception) {
            amount = stream.readInt64(exception);
            from_date = stream.readInt32(exception);
            provider = stream.readString(exception);
        }

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt64(amount);
            stream.writeInt32(from_date);
            stream.writeString(provider);
        }
    }

    public static class TL_broadcastRevenueTransactions extends TLObject {
        public static final int constructor = 0x87158466;

        public int count;
        public ArrayList<BroadcastRevenueTransaction> transactions = new ArrayList<>();

        public static TL_broadcastRevenueTransactions TLdeserialize(InputSerializedData stream, int constructor, boolean exception) {
            final TL_broadcastRevenueTransactions result = TL_broadcastRevenueTransactions.constructor != constructor ? null : new TL_broadcastRevenueTransactions();
            return TLdeserialize(TL_broadcastRevenueTransactions.class, result, stream, constructor, exception);
        }

        @Override
        public void readParams(InputSerializedData stream, boolean exception) {
            count = stream.readInt32(exception);
            transactions = Vector.deserialize(stream, BroadcastRevenueTransaction::TLdeserialize, exception);
        }

        @Override
        public void serializeToStream(OutputSerializedData stream) {
            stream.writeInt32(constructor);
            stream.writeInt32(this.count);
            Vector.serialize(stream, transactions);
        }
    }

}
