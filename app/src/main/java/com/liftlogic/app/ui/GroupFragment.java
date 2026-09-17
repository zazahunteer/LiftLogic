package com.liftlogic.app.ui;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;

import com.liftlogic.app.R;
import com.liftlogic.app.background.NetworkMonitor;
import com.liftlogic.app.core.engine.Week;
import com.liftlogic.app.core.model.UserProfile;
import com.liftlogic.app.data.AppData;
import com.liftlogic.app.data.DataCallback;
import com.liftlogic.app.data.Group;
import com.liftlogic.app.data.GroupMember;
import com.liftlogic.app.data.GroupRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Friends: a group with a live table of the week.
 * The table listens to the cloud, so it changes by itself the moment
 * another member logs a set on another phone.
 */
public class GroupFragment extends Fragment {
    /** Receives the answer of "create" or "join" and enters the group. */
    private final DataCallback<Group> enterGroup = new DataCallback<Group>() {
        @Override
        public void onSuccess(Group group) {
            setPending(false);
            if (group == null) {
                showMessage(R.string.group_not_found);
                return;
            }
            UserProfile profile = AppData.get().getProfile();
            profile.setGroupId(group.getId());
            AppData.get().saveProfile();
            AppData.get().publishGroupStats();
            currentGroup = group;
            if (isResumed() && !isHidden()) {
                render();
                startListening();
                // With a keyboard, focus moves to the group.
                getView().findViewById(R.id.shareCode).requestFocus();
            }
        }

        @Override
        public void onError(Exception error) {
            setPending(false);
            // The same request can be sent again from the message.
            if (getView() != null && lastRequest != null) {
                Runnable retry = lastRequest;
                Snackbar.make(getView(), R.string.error_generic, Snackbar.LENGTH_LONG)
                        .setAnchorView(requireActivity().findViewById(R.id.bottomStack))
                        .setAction(R.string.retry, action -> retry.run()).show();
            }
        }
    };

    /** The create or join request that is being sent, so it can be retried. */
    private Runnable lastRequest;
    private boolean pending;

    private Group currentGroup;
    /** Stops listening to the members. Null while nothing is listened to. */
    private Runnable stopListening;
    private LeaderboardAdapter adapter;

    private View emptyState;
    private View problemState;
    private View content;
    private TextView groupMembers;
    private TextView groupCode;
    private TextView leaveGroup;
    private View leaderboardEmpty;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_group, container, false);
        emptyState = view.findViewById(R.id.groupEmpty);
        content = view.findViewById(R.id.groupContent);
        problemState = view.findViewById(R.id.groupProblem);
        view.findViewById(R.id.groupRetry).setOnClickListener(button -> {
            render();
            startListening();
        });
        groupMembers = view.findViewById(R.id.groupMembers);
        groupCode = view.findViewById(R.id.groupCode);
        leaderboardEmpty = view.findViewById(R.id.leaderboardEmpty);

        adapter = new LeaderboardAdapter(AppData.get().getProfile().getUid());
        RecyclerView list = view.findViewById(R.id.leaderboard);
        list.setLayoutManager(new LinearLayoutManager(requireContext()));
        list.setAdapter(adapter);

        view.findViewById(R.id.createGroup).setOnClickListener(button -> askForText(true));
        view.findViewById(R.id.joinGroup).setOnClickListener(button -> askForText(false));
        view.findViewById(R.id.shareCode).setOnClickListener(button -> shareCode());
        leaveGroup = view.findViewById(R.id.leaveGroup);
        leaveGroup.setOnClickListener(button -> {
            if (ownsGroup()) {
                confirmDelete();
            } else {
                confirmLeave();
            }
        });
        return view;
    }

    @Override
    public void onResume() {
        super.onResume();
        if (!isHidden()) {
            render();
            startListening();
        }
    }

    @Override
    public void onPause() {
        stopListening();
        super.onPause();
    }

    /** The live connection runs only while the group is on screen. */
    @Override
    public void onHiddenChanged(boolean hidden) {
        super.onHiddenChanged(hidden);
        if (hidden) {
            stopListening();
        } else if (isResumed()) {
            render();
            startListening();
        }
    }

    private void render() {
        String groupId = AppData.get().getProfile().getGroupId();
        setPending(pending);
        // In a group, its real name is the heading.
        boolean loaded = currentGroup != null && groupId != null && groupId.equals(currentGroup.getId());
        ((HeaderHost) requireActivity()).setHeader(groupId == null ? ""
                : loaded ? currentGroup.getName() : getString(R.string.loading), null);
        emptyState.setVisibility(groupId == null ? View.VISIBLE : View.GONE);
        content.setVisibility(loaded ? View.VISIBLE : View.GONE);
        problemState.setVisibility(View.GONE);
        if (groupId == null) {
            return;
        }
        if (loaded) {
            groupCode.setText(currentGroup.getCode());
            leaveGroup.setText(ownsGroup() ? R.string.delete_group : R.string.leave_group);
            renderMembersCount();
            return;
        }
        AppData.get().groups().load(groupId, new DataCallback<Group>() {
            @Override
            public void onSuccess(Group group) {
                if (group == null) {
                    // The group was deleted: forget it.
                    AppData.get().getProfile().setGroupId(null);
                    AppData.get().saveProfile();
                    stopListening();
                    showMessage(R.string.group_gone);
                }
                currentGroup = group;
                if (isResumed() && getView() != null) {
                    render();
                }
            }

            @Override
            public void onError(Exception error) {
                if (isResumed() && getView() != null) {
                    showProblem(GroupRepository.denied(error));
                }
            }
        });
    }

    /** Somebody who is out of the group can enter another one; a lost connection can only be tried again. */
    private void showProblem(boolean notMember) {
        ((HeaderHost) requireActivity()).setHeader(notMember ? "" : getString(R.string.tab_group), null);
        emptyState.setVisibility(notMember ? View.VISIBLE : View.GONE);
        problemState.setVisibility(notMember ? View.GONE : View.VISIBLE);
        if (notMember) {
            showMessage(R.string.group_not_member);
        }
    }

    private boolean ownsGroup() {
        return currentGroup != null && Objects.equals(currentGroup.getOwnerId(), AppData.get().auth().uid());
    }

    private void renderMembersCount() {
        int count = adapter.getItemCount();
        groupMembers.setText(getResources().getQuantityString(R.plurals.group_members_count, count, count));
        leaderboardEmpty.setVisibility(count == 0 ? View.VISIBLE : View.GONE);
    }

    /** Starts the live connection to the members of the group. */
    private void startListening() {
        String groupId = AppData.get().getProfile().getGroupId();
        if (groupId == null || stopListening != null) {
            return;
        }
        stopListening = AppData.get().groups().listenMembers(groupId, new DataCallback<List<GroupMember>>() {
            private boolean sent;

            @Override
            public void onSuccess(List<GroupMember> members) {
                // The first answer may be the copy on this phone. Sent once: its own answer comes here too.
                sent = sent || AppData.get().groups().refresh(groupId, AppData.get().groupRow(), members);
                adapter.setMembers(members, Week.groupStart(LocalDate.now()));
                if (getView() != null) {
                    renderMembersCount();
                }
            }

            @Override
            public void onError(Exception error) {
                stopListening = null;
                if (currentGroup == null) {
                    return; // the group itself did not load either, and that is already said
                }
                if (GroupRepository.denied(error)) {
                    // The owner deleted the group while it was open: ask again what is left of it.
                    currentGroup = null;
                    render();
                } else {
                    showMessage(R.string.error_loading);
                }
            }
        });
    }

    private void stopListening() {
        if (stopListening != null) {
            stopListening.run();
            stopListening = null;
        }
    }

    /** A dialog with one text field: a name for a new group, or a code to join one. */
    private void askForText(boolean create) {
        if (!new NetworkMonitor(requireContext()).isOnline()) {
            showMessage(R.string.error_network);
            return;
        }
        new GroupTextDialog(requireContext(), create).show(text -> {
            if (pending) {
                return;
            }
            lastRequest = () -> {
                setPending(true);
                if (create) {
                    AppData.get().groups().create(text, AppData.get().groupRow(), enterGroup);
                } else {
                    AppData.get().groups().join(text.toUpperCase(Locale.US), AppData.get().groupRow(), enterGroup);
                }
            };
            lastRequest.run();
        });
    }

    /** While a request is on its way the two buttons wait, so one tap makes one group. */
    private void setPending(boolean value) {
        pending = value;
        View view = getView();
        if (view == null) {
            return;
        }
        Button create = view.findViewById(R.id.createGroup);
        Button join = view.findViewById(R.id.joinGroup);
        create.setEnabled(!value);
        join.setEnabled(!value);
        create.setText(value ? R.string.rd_group_sending : R.string.create_group);
    }

    /** Sends the join code with any app the user picks (an implicit intent). */
    private void shareCode() {
        if (currentGroup == null) {
            return;
        }
        Intent send = new Intent(Intent.ACTION_SEND)
                .setType("text/plain")
                .putExtra(Intent.EXTRA_TEXT,
                        getString(R.string.group_share_text, currentGroup.getName(), currentGroup.getCode()));
        startActivity(Intent.createChooser(send, getString(R.string.share_code)));
    }

    private void confirmLeave() {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.leave_group_title)
                .setMessage(R.string.leave_group_message)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.leave_group, (dialog, which) -> {
                    AppData data = AppData.get();
                    data.groups().leave(data.getProfile().getGroupId(), data.auth().uid());
                    forgetGroup();
                })
                .show();
    }

    /** The table belongs to all members, so the owner is told what they lose. */
    private void confirmDelete() {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.delete_group_title)
                .setMessage(R.string.delete_group_message)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.delete_group, (dialog, which) -> {
                    if (!new NetworkMonitor(requireContext()).isOnline()) {
                        showMessage(R.string.error_network);
                        return;
                    }
                    leaveGroup.setEnabled(false);
                    // The own row goes away with the others, and that is not an error to show.
                    stopListening();
                    AppData.get().groups().deleteGroup(currentGroup).addOnCompleteListener(result -> {
                        if (getView() == null) {
                            return;
                        }
                        leaveGroup.setEnabled(true);
                        if (result.isSuccessful()) {
                            forgetGroup();
                        } else {
                            showMessage(R.string.error_generic);
                            startListening();
                        }
                    });
                })
                .show();
    }

    private void forgetGroup() {
        AppData data = AppData.get();
        stopListening();
        data.getProfile().setGroupId(null);
        data.saveProfile();
        currentGroup = null;
        render();
        getView().findViewById(R.id.createGroup).requestFocus();
    }

    private void showMessage(int textResource) {
        if (getView() != null) {
            // Above the Resume row and the tabs, never under them.
            Snackbar.make(getView(), textResource, Snackbar.LENGTH_LONG)
                    .setAnchorView(requireActivity().findViewById(R.id.bottomStack)).show();
        }
    }
}
