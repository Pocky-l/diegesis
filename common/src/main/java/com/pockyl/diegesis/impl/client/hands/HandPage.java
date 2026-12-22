package com.pockyl.diegesis.impl.client.hands;

import com.pockyl.diegesis.api.client.HandFeel;
import com.pockyl.diegesis.api.client.book.Book;
import com.pockyl.diegesis.api.event.SceneEvent;
import com.pockyl.diegesis.impl.client.ClientStation;
import com.pockyl.diegesis.impl.client.scene.NodeInstance;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * A page of the book that lies on one hand, by its outer edge in the grip of the other: it goes over with the hand, turned once it is
 * over the spine, and falls back when it is let go before. Let go without having lifted it, the grip was a press where the hand is: the
 * corners and links of a page lie at its edge too.
 */
final class HandPage implements HandHold {
    private final ClientStation station;
    private final NodeInstance node;
    private final Book book;
    private final net.minecraft.world.InteractionHand hand;
    private boolean over;

    private HandPage(ClientStation station, NodeInstance node, Book book, net.minecraft.world.InteractionHand hand) {
        this.station = station;
        this.node = node;
        this.book = book;
        this.hand = hand;
    }

    /** A hand shut at the station: takes hold of the page whose edge it is at, or null when it is at none. */
    static HandPage take(ClientStation station, HandPose pose) {
        if (!station.isOnHand() || station.scene() == null) {
            return null;
        }
        Vector3f palm = null;
        for (NodeInstance node : station.scene().nodes()) {
            if (node.painter() instanceof Book book && node.isVisible() && node.isEnabled()) {
                palm = palm == null ? Hands.palmAt(station, pose, new Matrix4f()) : palm;
                if (book.takePage(inNode(node, palm))) {
                    return new HandPage(station, node, book, pose.hand());
                }
            }
        }
        return null;
    }

    private static Vector3f inNode(NodeInstance node, Vector3f palm) {
        return new Matrix4f(node.pickMatrix()).invert().transformPosition(palm, new Vector3f());
    }

    @Override
    public NodeInstance node() {
        return node;
    }

    @Override
    public void follow(HandPose pose) {
        if (!over && book.carryPage(inNode(node, Hands.palmAt(station, pose, new Matrix4f())))) {
            over = true;
            Hands.feel(hand, HandFeel.TICK);
        }
    }

    @Override
    public void release() {
        switch (over ? Book.LetGo.BACK : book.letGoPage()) {
            case PRESS -> {
                station.onEvent(new SceneEvent.Click(node.id(), 0));
                Hands.feel(hand, HandFeel.CLICK);
            }
            case TURNED -> Hands.feel(hand, HandFeel.TICK);
            case BACK -> {
            }
        }
    }

    @Override
    public void cancel() {
        if (!over) {
            book.letGoPage();
        }
    }
}
