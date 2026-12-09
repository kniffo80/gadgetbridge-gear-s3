package nodomain.freeyourgadget.gadgetbridge.service.devices.samsung.gear.sap;

import java.security.SecureRandom;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/** Phone-initiated, receive-only API-999 service connection state. */
public final class SapPedometerServiceConnector {
    public enum State { IDLE, PENDING, ESTABLISHED, TERMINATING, FAILED }
    private static final int MAX_DYNAMIC_SESSION = 992;
    private final SapPedometerServiceRegistration local;
    private final SecureRandom random;
    private final Set<Integer> reservedSessions = new HashSet<>();
    private State state = State.IDLE;
    private int pendingSessionId = -1;
    private int applicationSessionId = -1;
    /** True when the watch opened the current session (phone is the acceptor). */
    private boolean peerInitiated;

    public SapPedometerServiceConnector(final SapPedometerServiceRegistration local) {
        this(local, new SecureRandom());
    }

    SapPedometerServiceConnector(final SapPedometerServiceRegistration local, final SecureRandom random) {
        if (local == null || random == null) throw new IllegalArgumentException("Missing pedometer connection state");
        this.local = local;
        this.random = random;
    }

    public SapServiceConnectionRequest createRequest(final Set<Integer> externallyUsedSessions) {
        if (state != State.IDLE) throw new IllegalStateException("watch pedometer connection was already attempted");
        final SapPedometerServiceRegistration.RemoteDescriptor remote = local.getRemoteProvider();
        if (remote == null) throw new IllegalStateException("Missing Gear watch pedometer provider descriptor");
        pendingSessionId = allocateSessionId(externallyUsedSessions == null ? Collections.<Integer>emptySet() : externallyUsedSessions);
        reservedSessions.add(pendingSessionId);
        peerInitiated = false;
        state = State.PENDING;
        return new SapServiceConnectionRequest(remote.getComponentId(), local.getComponentId(),
                SapPedometerServiceRegistration.PROFILE, Collections.singletonList(new SapServiceConnectionRequest.Session(
                pendingSessionId, SapPedometerServiceRegistration.API_CHANNEL,
                new SapQosDescriptor(SapPedometerServiceRegistration.QOS_TYPE,
                        SapPedometerServiceRegistration.QOS_DATA_RATE,
                        SapPedometerServiceRegistration.QOS_CLASS),
                SapPedometerServiceRegistration.PAYLOAD_TYPE)));
    }

    public void handleResponse(final SapServiceConnectionResponse response) {
        if (state != State.PENDING || response == null) throw new IllegalStateException("Unexpected watch pedometer connection response");
        final SapPedometerServiceRegistration.RemoteDescriptor remote = local.getRemoteProvider();
        if (remote == null || response.getAcceptorSlot() != remote.getComponentId()
                || response.getInitiatorSlot() != local.getComponentId()
                || !SapPedometerServiceRegistration.PROFILE.equals(response.getProfile())
                || response.getSessionIds().size() != 1 || response.getSessionIds().get(0) != pendingSessionId) {
            fail();
            throw new IllegalArgumentException("Invalid Gear watch pedometer connection response");
        }
        if (response.getStatus() != SapServiceConnectionResponse.STATUS_SUCCESS) {
            fail();
            throw new IllegalStateException("Gear rejected watch pedometer connection, status=" + response.getStatus());
        }
        applicationSessionId = pendingSessionId;
        pendingSessionId = -1;
        state = State.ESTABLISHED;
    }

    /**
     * Accepts the watch-initiated API999 session that follows the capability exchange.
     * After answering the rich capability request the Gear tears down the phone-initiated
     * session and opens a provider-to-consumer session itself; rejecting that request leaves
     * CommonSync—and therefore health sync—permanently idle.
     *
     * <p>The watch only opens a session when it wants to talk, so its request also replaces a
     * session the phone still considers open or is still negotiating: that one is stale.
     */
    public SapServiceConnectionResponse handlePeerRequest(final SapServiceConnectionRequest request,
                                                          final Set<Integer> externallyUsedSessions) {
        final Set<Integer> externallyUsed = new HashSet<>(externallyUsedSessions == null
                ? Collections.<Integer>emptySet() : externallyUsedSessions);
        // The session being replaced does not collide with its replacement.
        externallyUsed.removeAll(reservedSessions);
        final int status = validatePeerRequest(request, externallyUsed);
        if (status == SapServiceConnectionResponse.STATUS_SUCCESS) {
            final int sessionId = request.getSessions().get(0).getSessionId();
            reservedSessions.clear();
            pendingSessionId = -1;
            applicationSessionId = sessionId;
            reservedSessions.add(sessionId);
            peerInitiated = true;
            state = State.ESTABLISHED;
        }
        return new SapServiceConnectionResponse(request.getInitiatorComponentId(), request.getAcceptorComponentId(),
                request.getProfile(), status,
                status == SapServiceConnectionResponse.STATUS_SUCCESS
                        ? Collections.singletonList(applicationSessionId) : requestedIds(request));
    }

    private int validatePeerRequest(final SapServiceConnectionRequest request, final Set<Integer> externallyUsed) {
        final SapPedometerServiceRegistration.RemoteDescriptor remote = local.getRemoteProvider();
        if (remote == null || request == null
                || request.getAcceptorComponentId() != local.getComponentId()
                || request.getInitiatorComponentId() != remote.getComponentId()
                || !SapPedometerServiceRegistration.PROFILE.equals(request.getProfile())
                || request.getSessions().size() != 1) {
            return SapServiceConnectionResponse.STATUS_REJECTED;
        }
        final SapServiceConnectionRequest.Session session = request.getSessions().get(0);
        if (session.getSessionId() < 1 || session.getSessionId() > MAX_DYNAMIC_SESSION
                || session.getChannelId() != SapPedometerServiceRegistration.API_CHANNEL
                || session.getQos().getType() != SapPedometerServiceRegistration.QOS_TYPE
                || session.getQos().getDataRate() != SapPedometerServiceRegistration.QOS_DATA_RATE
                || session.getQos().getClassType() != SapPedometerServiceRegistration.QOS_CLASS
                || session.getPayloadType() != SapPedometerServiceRegistration.PAYLOAD_TYPE) {
            return SapServiceConnectionResponse.STATUS_REJECTED;
        }
        return externallyUsed.contains(session.getSessionId())
                ? SapServiceConnectionResponse.STATUS_SESSION_COLLISION
                : SapServiceConnectionResponse.STATUS_SUCCESS;
    }

    private static java.util.List<Integer> requestedIds(final SapServiceConnectionRequest request) {
        final java.util.ArrayList<Integer> ids = new java.util.ArrayList<>();
        if (request != null) {
            for (final SapServiceConnectionRequest.Session session : request.getSessions()) {
                ids.add(session.getSessionId());
            }
        }
        return ids;
    }

    public SapServiceConnectionTermination createTermination() {
        if (state != State.ESTABLISHED) throw new IllegalStateException("watch pedometer service is not established");
        final SapPedometerServiceRegistration.RemoteDescriptor remote = local.getRemoteProvider();
        if (remote == null) throw new IllegalStateException("Missing Gear watch pedometer provider descriptor");
        state = State.TERMINATING;
        // A termination reverses the direction of the original connection request. For a
        // phone-initiated session the phone was the initiator; for the session the watch opens
        // after the capability exchange the phone is the acceptor.
        return new SapServiceConnectionTermination(
                peerInitiated ? remote.getComponentId() : local.getComponentId(),
                peerInitiated ? local.getComponentId() : remote.getComponentId(),
                SapPedometerServiceRegistration.PROFILE);
    }

    public void handleTerminationResponse(final SapServiceConnectionTerminationResponse response) {
        if (state != State.TERMINATING || response == null) {
            throw new IllegalStateException("Unexpected watch pedometer termination response");
        }
        final SapPedometerServiceRegistration.RemoteDescriptor remote = local.getRemoteProvider();
        // The Gear identifies the session's consumer/acceptor (phone) and provider/initiator
        // (watch) in the termination response, independent of who opened the session.
        if (remote == null || response.getAcceptorComponentId() != local.getComponentId()
                || response.getInitiatorComponentId() != remote.getComponentId()
                || !SapPedometerServiceRegistration.PROFILE.equals(response.getProfile())) {
            fail();
            throw new IllegalArgumentException("Invalid Gear watch pedometer termination response");
        }
        if (response.getStatus() != SapServiceConnectionTerminationResponse.STATUS_SUCCESS) {
            fail();
            throw new IllegalStateException("Gear rejected watch pedometer termination, status=" + response.getStatus());
        }
        clear();
    }

    public boolean matchesPeerTermination(final SapServiceConnectionTermination termination) {
        final SapPedometerServiceRegistration.RemoteDescriptor remote = local.getRemoteProvider();
        final int expectedAcceptor = peerInitiated ? remote.getComponentId() : local.getComponentId();
        final int expectedInitiator = peerInitiated ? local.getComponentId() : remote.getComponentId();
        return state == State.ESTABLISHED && termination != null && remote != null
                && termination.getAcceptorComponentId() == expectedAcceptor
                && termination.getInitiatorComponentId() == expectedInitiator
                && SapPedometerServiceRegistration.PROFILE.equals(termination.getProfile());
    }

    public void clear() {
        reservedSessions.clear();
        pendingSessionId = -1;
        applicationSessionId = -1;
        peerInitiated = false;
        state = State.IDLE;
    }

    private int allocateSessionId(final Set<Integer> externallyUsed) {
        for (int attempts = 0; attempts < MAX_DYNAMIC_SESSION * 2; attempts++) {
            final int candidate = random.nextInt(MAX_DYNAMIC_SESSION) + 1;
            if (!reservedSessions.contains(candidate) && !externallyUsed.contains(candidate)) return candidate;
        }
        throw new IllegalStateException("No free dynamic SAP watch pedometer session ID");
    }

    private void fail() {
        if (pendingSessionId >= 1) reservedSessions.remove(pendingSessionId);
        pendingSessionId = -1;
        state = State.FAILED;
    }

    public State getState() { return state; }
    public int getApplicationSessionId() { return applicationSessionId; }
    public boolean isApplicationSession(final int sessionId) { return state == State.ESTABLISHED && sessionId == applicationSessionId; }
}
