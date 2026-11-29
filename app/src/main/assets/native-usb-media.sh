#!/system/bin/sh
# Private read-only media lease. Paths and owner identity come from the app, never a shell command field.
set -e
lun=$1
image=$2
stop=$3
done_file=$4
ready=$5
owner_stat=$6
owner_start=$7
previous_ro=$8
owned_path=$(readlink -f "$image")
is_owned() {
    [ -n "$current" ] && [ "$(readlink -f "$current")" = "$owned_path" ]
}
cleanup() {
    trap - EXIT TERM INT HUP
    set +e
    current=$(cat "$lun/file")
    result=external_change
    if is_owned; then
        printf '\n' > "$lun/file"
        current=$(cat "$lun/file")
        if is_owned && [ -w "$lun/forced_eject" ]; then
            printf '1\n' > "$lun/forced_eject"
        fi
        if [ -n "$(cat "$lun/file")" ]; then result=detach_failed; else printf '%s\n' "$previous_ro" > "$lun/ro"; result=detached; fi
    elif [ -z "$current" ]; then
        printf '%s\n' "$previous_ro" > "$lun/ro"
        result=detached
    fi
    if [ "$result" != detach_failed ]; then rm -f "$image"; fi
    printf '%s\n' "$result" > "$done_file"
}
trap cleanup EXIT
trap 'cleanup; exit 0' TERM INT HUP
[ -z "$(cat "$lun/file")" ]
printf '1\n' > "$lun/ro"
printf '%s\n' "$image" > "$lun/file"
current=$(cat "$lun/file")
is_owned
printf 'ready\n' > "$ready"
while [ ! -e "$stop" ] && [ "$(readlink -f "$(cat "$lun/file")")" = "$owned_path" ] && [ "$(sed 's/.*) //' "$owner_stat" 2>/dev/null | awk '{print $20}')" = "$owner_start" ]; do sleep 0.2; done
cleanup
