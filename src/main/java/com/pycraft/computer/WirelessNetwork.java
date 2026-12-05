package com.pycraft.computer;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Global wireless modem channel router for computer-to-computer / turtle messaging.
 */
public final class WirelessNetwork {

    public static final WirelessNetwork INSTANCE = new WirelessNetwork();

    private final Map<Integer, Set<Integer>> openChannels = new HashMap<>();
    private final Map<Integer, Deque<List<Object>>> mailboxes = new HashMap<>();

    private WirelessNetwork() {}

    public void open(int computerId, int channel) {
        openChannels.computeIfAbsent(computerId, k -> new HashSet<>()).add(channel);
    }

    public void close(int computerId, int channel) {
        Set<Integer> set = openChannels.get(computerId);
        if (set != null) set.remove(channel);
    }

    public boolean isOpen(int computerId, int channel) {
        Set<Integer> set = openChannels.get(computerId);
        return set != null && set.contains(channel);
    }

    public void transmit(int senderId, int channel, int replyChannel, Object message) {
        for (var entry : openChannels.entrySet()) {
            int targetId = entry.getKey();
            if (targetId == senderId) continue;
            if (entry.getValue().contains(channel)) {
                Deque<List<Object>> q = mailboxes.computeIfAbsent(targetId, k -> new ArrayDeque<>());
                if (q.size() >= 64) q.removeFirst();
                List<Object> packet = new ArrayList<>(4);
                packet.add(Long.valueOf(channel));
                packet.add(Long.valueOf(replyChannel));
                packet.add(message);
                packet.add(Long.valueOf(senderId));
                q.addLast(packet);
            }
        }
    }

    public boolean hasMessage(int computerId) {
        Deque<List<Object>> q = mailboxes.get(computerId);
        return q != null && !q.isEmpty();
    }

    public List<Object> receive(int computerId) {
        Deque<List<Object>> q = mailboxes.get(computerId);
        if (q == null || q.isEmpty()) return null;
        return q.removeFirst();
    }

    public void clearComputer(int computerId) {
        openChannels.remove(computerId);
        mailboxes.remove(computerId);
    }
}
