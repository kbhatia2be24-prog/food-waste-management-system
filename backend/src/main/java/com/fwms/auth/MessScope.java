package com.fwms.auth;

import com.fwms.common.BusinessRuleException;
import com.fwms.mess.Mess;
import com.fwms.mess.MessRepository;
import com.fwms.user.Role;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * Decides which messes a request may touch. Scoping lives here, behind the service layer, rather
 * than in the UI: a manager cannot reach another mess's data by changing a query parameter, because
 * their mess is taken from their own record and never from the request.
 */
@Component
public class MessScope {

    private final MessRepository messes;

    public MessScope(MessRepository messes) {
        this.messes = messes;
    }

    /** The one mess a manager operates. Rejected for an account that has none assigned. */
    public Long requireOwnMess(AuthenticatedUser principal) {
        if (principal.messId() == null) {
            throw new BusinessRuleException(
                    "Your account is not assigned to a mess, so there is nothing to show. "
                            + "Ask an administrator to assign one.");
        }
        return principal.messId();
    }

    /**
     * Every mess the caller may read: all of them for an admin, their own for anyone else. An
     * admin may narrow it with a mess id; anyone else asking for another mess is refused.
     */
    public List<Long> visible(AuthenticatedUser principal, Long requestedMessId) {
        if (principal.role() == Role.ADMIN) {
            if (requestedMessId != null) {
                return List.of(requestedMessId);
            }
            return messes.findAll().stream().map(Mess::getId).toList();
        }
        Long own = requireOwnMess(principal);
        if (requestedMessId != null && !requestedMessId.equals(own)) {
            throw new BusinessRuleException("You can only see data for your own mess.");
        }
        return List.of(own);
    }
}
