package edu.harvard.iq.dataverse.users;

import edu.harvard.iq.dataverse.notification.dto.UserNotificationDTO;
import edu.harvard.iq.dataverse.notification.dto.UserNotificationMapper;
import edu.harvard.iq.dataverse.persistence.user.AuthenticatedUser;
import edu.harvard.iq.dataverse.persistence.user.UserNotification;
import edu.harvard.iq.dataverse.persistence.user.UserNotificationQuery;
import edu.harvard.iq.dataverse.persistence.user.UserNotificationQueryResult;
import edu.harvard.iq.dataverse.persistence.user.UserNotificationRepository;
import edu.harvard.iq.dataverse.util.PrimefacesUtil;
import org.apache.commons.lang3.StringUtils;
import org.primefaces.model.FilterMeta;
import org.primefaces.model.LazyDataModel;
import org.primefaces.model.SortOrder;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@SuppressWarnings("serial")
public class LazyUserNotificationsDataModel extends LazyDataModel<UserNotificationDTO> {

    private final AuthenticatedUser authenticatedUser;
    private final UserNotificationRepository userNotificationRepository;
    private final UserNotificationMapper userNotificationMapper;
    private final boolean markViewedAsRead;
    private Map<String, UserNotificationDTO> notifications;

    // -------------------- CONSTRUCTORS --------------------

    public LazyUserNotificationsDataModel(final AuthenticatedUser authenticatedUser, 
    		final UserNotificationRepository userNotificationRepository, 
    		final UserNotificationMapper userNotificationMapper, 
    		final boolean markViewedAsRead) {
        this.userNotificationRepository = userNotificationRepository;
        this.authenticatedUser = authenticatedUser;
        this.userNotificationMapper = userNotificationMapper;
        this.markViewedAsRead = markViewedAsRead;
    }

    // -------------------- LOGIC --------------------

    @Override
    public UserNotificationDTO getRowData(final String rowId) {
        return this.notifications.get(rowId);
    }

    @Override
    public Object getRowKey(final UserNotificationDTO notification) {
        return notification.getId().toString();
    }

    @Override
    public List<UserNotificationDTO> load(final int first, final int pageSize, 
    		final String sortField, final SortOrder sortOrder, 
    		final Map<String, FilterMeta> filterMeta) {
    	
        final String filterValue = getGlobalFilterValue(filterMeta);

        this.notifications = new HashMap<>();
        final List<UserNotificationDTO> notificationDTOList = new ArrayList<>();

        final UserNotificationQueryResult result = this.userNotificationRepository
        		.query(UserNotificationQuery.newQuery()
                .withUserId(this.authenticatedUser.getId())
                .withSearchLabel(filterValue)
                .withOffset(first)
                .withResultLimit(pageSize)
                .withAscending(sortOrder == SortOrder.ASCENDING));

        for (final UserNotification notification : result.getResult()) {
            final UserNotificationDTO dto = this.userNotificationMapper.toDTO(notification);
            this.notifications.put(notification.getId().toString(), dto);
            notificationDTOList.add(dto);

            if (!notification.isReadNotification() && this.markViewedAsRead) {
                notification.setReadNotification(true);
                this.userNotificationRepository.save(notification);
            }
        }

        this.setRowCount(result.getTotalCount().intValue());

        return notificationDTOList;
    }

    // -------------------- PRIVATE --------------------

    private String getGlobalFilterValue(final Map<String, FilterMeta> filterMeta) {
        final FilterMeta globalFilter = filterMeta
        		.getOrDefault(PrimefacesUtil.GLOBAL_FILTER_KEY, null);
        return Objects.toString(
        		globalFilter != null && globalFilter.getFilterValue() != null 
        			? globalFilter.getFilterValue() 
        			: StringUtils.EMPTY);
    }
}
