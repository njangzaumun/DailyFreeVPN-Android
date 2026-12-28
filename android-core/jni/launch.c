// Pass Android's TUN descriptor across exec without a key in argv or on disk.
#define _GNU_SOURCE
#include <sys/prctl.h>
#include <sys/socket.h>
#include <sys/un.h>
#include <signal.h>
#include <unistd.h>
#include <fcntl.h>
#include <stddef.h>
#include <string.h>
#include <stdlib.h>
#include <stdio.h>

int main(int argc, char **argv) {
    if (argc != 3) return 10;
    pid_t parent = getppid();
    if (parent <= 1 || prctl(PR_SET_PDEATHSIG, SIGKILL) || getppid() != parent) return 11;
    alarm(12);
    struct sockaddr_un address = {.sun_family = AF_UNIX};
    size_t length = strlen(argv[1]);
    if (length > sizeof(address.sun_path)-2) return 12;
    memcpy(address.sun_path+1, argv[1], length);
    int listener = socket(AF_UNIX, SOCK_STREAM | SOCK_CLOEXEC, 0);
    if (listener < 0 || bind(listener, (struct sockaddr *)&address,
            offsetof(struct sockaddr_un,sun_path)+1+length) || listen(listener, 1)) return 13;
    int conn = accept4(listener, NULL, NULL, SOCK_CLOEXEC);
    close(listener);
    struct ucred peer;
    socklen_t size = sizeof(peer);
    if (conn < 0 || getsockopt(conn,SOL_SOCKET,SO_PEERCRED,&peer,&size) ||
            peer.uid != getuid() || peer.pid != parent) return 14;
    char marker;
    struct iovec iov = {&marker,1};
    union { struct cmsghdr c; unsigned char buf[CMSG_SPACE(sizeof(int))]; } ancillary;
    struct msghdr msg = {.msg_iov=&iov,.msg_iovlen=1,
        .msg_control=ancillary.buf,.msg_controllen=sizeof(ancillary.buf)};
    if (recvmsg(conn,&msg,0)!=1 || marker!='T' || (msg.msg_flags&MSG_CTRUNC)) return 15;
    struct cmsghdr *h = CMSG_FIRSTHDR(&msg);
    if (!h || h->cmsg_level!=SOL_SOCKET || h->cmsg_type!=SCM_RIGHTS ||
            h->cmsg_len!=CMSG_LEN(sizeof(int))) return 16;
    int tun;
    memcpy(&tun,CMSG_DATA(h),sizeof(tun));
    close(conn);
    if (tun < 3 || fcntl(tun,F_SETFD,0)!=0) return 17;
    char number[16];
    snprintf(number,sizeof(number),"%d",tun);
    if (setenv("XRAY_TUN_FD",number,1) || setenv("GOMAXPROCS","2",1)) return 18;
    alarm(0);
    execl(argv[2], "xray", "run", "-format", "json", "-config", "stdin:", (char*)NULL);
    return 19;
}
