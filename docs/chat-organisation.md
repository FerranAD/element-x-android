# Chat organisation

In Settings, **Chat organisation** controls the chat list for the current Matrix account. Favourites appear at the top by default. You can also show the low-priority section, choose its initial expansion state, or show the number of unread conversations when it is collapsed. Changing the collapse default applies it immediately. Toggling the section in the chat list saves the new expansion state for that account.

Favourite and low-priority membership use the Matrix `m.favourite` and `m.lowpriority` room tags. When a room has both tags, it is displayed as a favourite. Both tags remain on the server until an explicit tag action changes them. Low-priority grouping applies to the unfiltered chat list. Filters, Spaces and search can still surface low-priority conversations. The low-priority tag carries no notification setting.

Resetting chat organisation restores the local defaults for the account and keeps Matrix tags, notification settings and other account preferences intact.

The current Android room summary exposes favourite membership without the tag's optional `order` value. The pinned section sorts by Matrix room ID to keep the order stable as conversations receive new messages. Pinning order across devices still requires access to the tag's order value.
