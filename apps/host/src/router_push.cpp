/**
 * @file src/router_push.cpp
 * @brief Gets the first messages of a connection back through a home router without delay.
 */
// standard includes
#include <string_view>

// local includes
#include "router_push.h"

using namespace std::literals;

namespace router_push {
  namespace asio = boost::asio;

  constexpr std::size_t group = 32;
  constexpr auto ask = "LSPUSH"sv;  // the same in RouterPush.java

  answers_t::answers_t(const asio::ip::udp::endpoint &at, allowed_t allowed):
      allowed {std::move(allowed)} {
    socket.open(at.protocol(), failed);
    if (!failed && at.address().is_v6()) {
      socket.set_option(asio::ip::v6_only {false}, failed);
    }
    if (!failed) {
      socket.bind(at, failed);
    }
    if (!failed) {
      receive();
      worker = std::thread {[this] {
        io.run();
      }};
    }
  }

  answers_t::~answers_t() {
    io.stop();
    if (worker.joinable()) {
      worker.join();
    }
  }

  std::uint16_t answers_t::port() const {
    boost::system::error_code ec;
    return socket.local_endpoint(ec).port();
  }

  void answers_t::receive() {
    socket.async_receive_from(asio::buffer(packet), from, [this](const boost::system::error_code &ec, std::size_t size) {
      if (!ec) {
        received(size);
      } else if (ec != asio::error::connection_reset && ec != asio::error::connection_refused && ec != asio::error::network_reset && ec != asio::error::message_size) {
        return;  // those four only say that a phone has gone, or that something else was sent here
      }
      receive();
    });
  }

  void answers_t::received(std::size_t size) {
    if (std::string_view {packet.data(), size} != ask) {
      return;
    }
    if (from != asker) {
      asker = from;
      asked = 0;
      answers = allowed(from.address());
    }
    if (!answers || ++asked < group) {
      return;
    }
    asked = 0;
    static constexpr std::array<char, ask.size()> nothing {};
    for (std::size_t i = 0; i < group; ++i) {
      boost::system::error_code ignored;
      socket.send_to(asio::buffer(nothing), from, 0, ignored);
    }
  }
}  // namespace router_push
